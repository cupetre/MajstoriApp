using System.Net.Mail;
using System.Security.Cryptography;
using System.Text.RegularExpressions;
using Microsoft.AspNetCore.Identity;
using Microsoft.EntityFrameworkCore;
using Rapportino.Api.Data;

namespace Rapportino.Api;

public sealed record RegisterRequest(string? FullName, string? Phone, string? Email, string? Password, string? Occupation);

/// <summary>Login is the phone number or the email, whichever the person typed.</summary>
public sealed record LoginRequest(string? Login, string? Password);

public sealed record Account(Guid Id, string FullName, string Phone, string? Email, string Occupation)
{
    public static Account From(Electrician e) => new(e.Id, e.Name, e.Phone, e.Email, e.Occupation);
}

/// <summary>The token is sent once; the phone keeps it and stays logged in.</summary>
public sealed record LoggedIn(string Token, Account Account);

/// <summary>
/// Registration, log in and passwords. Errors are codes: the app turns them into its own words.
/// A wrong password is a 400: phones drop the body of a 401, which here only means "this phone is logged out".
/// </summary>
public sealed partial class Accounts
{
    public const string RateLimit = "accounts";
    public const int MinPassword = 8;
    private const int MaxPassword = 200;
    private const int FailuresBeforeLock = 10;
    private static readonly TimeSpan LockTime = TimeSpan.FromMinutes(10);

    public static readonly IReadOnlyList<string> Occupations =
        ["electrician", "plumber", "heating_cooling", "painter", "tiler", "carpenter", "builder", "other"];

    private readonly PasswordHasher<Electrician> _hasher = new();
    private readonly string _noOnesHash;

    public Accounts() => _noOnesHash = _hasher.HashPassword(null!, Auth.NewToken());

    public void SetPassword(Electrician e, string password)
    {
        e.PasswordHash = _hasher.HashPassword(e, password);
        e.FailedLogins = 0;
        e.LockedUntil = null;
    }

    [GeneratedRegex(@"[\s\-/().]")]
    private static partial Regex PhoneSeparators();

    /// <summary>
    /// One form per number, however it was typed: "070 123 456", "070/123-456", "+389 70 123 456" and
    /// "00389 70 123456" are the same phone. No country code means Macedonia. Null if it is not a phone number.
    /// </summary>
    public static string? NormalizePhone(string? typed)
    {
        var s = PhoneSeparators().Replace(typed ?? "", "");
        if (s.StartsWith("00", StringComparison.Ordinal)) s = "+" + s[2..];
        else if (s.StartsWith("389", StringComparison.Ordinal) && s.Length == 11) s = "+" + s;
        else if (s.StartsWith('0')) s = "+389" + s[1..];
        else if (s.Length == 8 && s[0] == '7') s = "+389" + s;
        if (s.StartsWith("+3890", StringComparison.Ordinal)) s = "+389" + s[5..];

        if (!s.StartsWith('+') || !s.AsSpan(1).ToString().All(char.IsAsciiDigit)) return null;
        var digits = s.Length - 1;
        return s.StartsWith("+389", StringComparison.Ordinal) ? (digits == 11 ? s : null) : (digits is >= 8 and <= 15 ? s : null);
    }

    public static string? NormalizeEmail(string? typed)
    {
        var s = typed?.Trim().ToLowerInvariant() ?? "";
        return MailAddress.TryCreate(s, out var m) && m.Address == s && m.Host.Contains('.') ? s : null;
    }

    public async Task<IResult> Register(RegisterRequest r, AppDb db, CancellationToken ct)
    {
        var name = r.FullName?.Trim() ?? "";
        if (name.Length is < 2 or > 100) return Error("name_invalid");
        if (NormalizePhone(r.Phone) is not { } phone) return Error("phone_invalid");
        string? email = null;
        if (!string.IsNullOrWhiteSpace(r.Email) && (email = NormalizeEmail(r.Email)) is null) return Error("email_invalid");
        if (r.Password is not { Length: >= MinPassword and <= MaxPassword }) return Error("password_invalid");
        if (r.Occupation is null || !Occupations.Contains(r.Occupation)) return Error("occupation_invalid");

        if (await db.Electricians.AnyAsync(e => e.Phone == phone, ct)) return Error("phone_taken", 409);
        if (email is not null && await db.Electricians.AnyAsync(e => e.Email == email, ct)) return Error("email_taken", 409);

        var electrician = new Electrician { Name = name, Phone = phone, Email = email, Occupation = r.Occupation };
        SetPassword(electrician, r.Password);
        db.Electricians.Add(electrician);
        var token = NewSession(electrician, db);
        try
        {
            await db.SaveChangesAsync(ct);
        }
        catch (DbUpdateException ex) when (ex.InnerException is Npgsql.PostgresException { SqlState: Npgsql.PostgresErrorCodes.UniqueViolation } pg)
        {
            // Two taps on "Register" at the same moment.
            return Error(pg.ConstraintName?.Contains("Email") == true ? "email_taken" : "phone_taken", 409);
        }
        return Results.Ok(new LoggedIn(token, Account.From(electrician)));
    }

    public async Task<IResult> LogIn(LoginRequest r, AppDb db, CancellationToken ct)
    {
        var typed = r.Login ?? "";
        var password = r.Password is { Length: <= MaxPassword } p ? p : "";
        Electrician? e = null;
        if (typed.Contains('@'))
        {
            if (NormalizeEmail(typed) is { } email) e = await db.Electricians.FirstOrDefaultAsync(x => x.Email == email, ct);
        }
        else if (NormalizePhone(typed) is { } phone)
        {
            e = await db.Electricians.FirstOrDefaultAsync(x => x.Phone == phone, ct);
        }

        if (e is null || e.PasswordHash == "")
        {
            _hasher.VerifyHashedPassword(null!, _noOnesHash, password); // same answer, same time as a wrong password
            return Error("wrong_login");
        }
        if (e.LockedUntil > DateTimeOffset.UtcNow) return Error("too_many_attempts", 429);

        var result = _hasher.VerifyHashedPassword(e, e.PasswordHash, password);
        if (result == PasswordVerificationResult.Failed)
        {
            if (++e.FailedLogins >= FailuresBeforeLock)
            {
                e.FailedLogins = 0;
                e.LockedUntil = DateTimeOffset.UtcNow + LockTime;
            }
            await db.SaveChangesAsync(ct);
            return Error("wrong_login");
        }

        if (result == PasswordVerificationResult.SuccessRehashNeeded) SetPassword(e, password);
        e.FailedLogins = 0;
        e.LockedUntil = null;
        var token = NewSession(e, db);
        await db.SaveChangesAsync(ct);
        return Results.Ok(new LoggedIn(token, Account.From(e)));
    }

    /// <summary>Sets a new random password, logs out every phone and returns the password. Null if there is no such account.</summary>
    public async Task<string?> ResetPassword(Guid id, AppDb db, CancellationToken ct)
    {
        var e = await db.Electricians.FirstOrDefaultAsync(x => x.Id == id, ct);
        if (e is null) return null;
        var password = RandomNumberGenerator.GetString("abcdefghjkmnpqrstuvwxyz23456789", 10); // no l/1, o/0, i
        SetPassword(e, password);
        db.Sessions.RemoveRange(await db.Sessions.Where(s => s.ElectricianId == id).ToListAsync(ct));
        await db.SaveChangesAsync(ct);
        return password;
    }

    private static string NewSession(Electrician e, AppDb db)
    {
        var token = Auth.NewToken();
        db.Sessions.Add(new Session { ElectricianId = e.Id, TokenHash = Auth.Hash(token) });
        return token;
    }

    private static IResult Error(string code, int status = 400) => Results.Json(new { error = code }, statusCode: status);
}

public static class AccountEndpoints
{
    public static void MapAccounts(this WebApplication app)
    {
        var open = app.MapGroup("/api/account").RequireRateLimiting(Accounts.RateLimit);
        open.MapPost("/register", (RegisterRequest r, Accounts a, AppDb db, CancellationToken ct) => a.Register(r, db, ct));
        open.MapPost("/login", (LoginRequest r, Accounts a, AppDb db, CancellationToken ct) => a.LogIn(r, db, ct));

        var mine = app.MapGroup("/api/account").RequireElectrician();
        mine.MapGet("", (HttpContext http) => Account.From(http.CurrentElectrician()));
        mine.MapPost("/logout", async (HttpContext http, AppDb db, CancellationToken ct) =>
        {
            var id = http.CurrentSession();
            await db.Sessions.Where(s => s.Id == id).ExecuteDeleteAsync(ct);
            return Results.NoContent();
        });
    }
}
