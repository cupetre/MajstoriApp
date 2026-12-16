using System.Security.Cryptography;
using System.Text;
using Microsoft.EntityFrameworkCore;
using Rapportino.Api.Data;

namespace Rapportino.Api;

public static class Auth
{
    public static string NewToken() => Convert.ToBase64String(RandomNumberGenerator.GetBytes(24))
        .Replace('+', '-').Replace('/', '_').TrimEnd('=');

    public static string Hash(string token) =>
        Convert.ToHexStringLower(SHA256.HashData(Encoding.UTF8.GetBytes(token)));

    /// <summary>Phone requests: "Authorization: Bearer &lt;token&gt;". Puts the electrician in HttpContext.Items.</summary>
    public static RouteGroupBuilder RequireElectrician(this RouteGroupBuilder group) =>
        group.AddEndpointFilter(async (ctx, next) =>
        {
            var http = ctx.HttpContext;
            var header = http.Request.Headers.Authorization.ToString();
            if (!header.StartsWith("Bearer ", StringComparison.Ordinal)) return Results.Unauthorized();

            var db = http.RequestServices.GetRequiredService<AppDb>();
            var hash = Hash(header["Bearer ".Length..].Trim());
            var session = await db.Sessions.AsNoTracking().Include(s => s.Electrician).FirstOrDefaultAsync(s => s.TokenHash == hash);
            if (session is null) return Results.Unauthorized();

            http.Items[nameof(Electrician)] = session.Electrician;
            http.Items[nameof(Session)] = session.Id;
            return await next(ctx);
        });

    public static Electrician CurrentElectrician(this HttpContext http) => (Electrician)http.Items[nameof(Electrician)]!;

    public static Guid CurrentSession(this HttpContext http) => (Guid)http.Items[nameof(Session)]!;

    /// <summary>Review requests: "X-Admin-Key: &lt;Admin:Key&gt;". Refuses everything when no key is configured.</summary>
    public static RouteGroupBuilder RequireAdmin(this RouteGroupBuilder group) =>
        group.AddEndpointFilter(async (ctx, next) =>
        {
            var http = ctx.HttpContext;
            var expected = http.RequestServices.GetRequiredService<IConfiguration>()["Admin:Key"];
            var given = http.Request.Headers["X-Admin-Key"].ToString();
            if (string.IsNullOrEmpty(expected) ||
                !CryptographicOperations.FixedTimeEquals(Encoding.UTF8.GetBytes(given), Encoding.UTF8.GetBytes(expected)))
                return Results.Unauthorized();
            return await next(ctx);
        });
}
