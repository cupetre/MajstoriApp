using System.Net;
using System.Net.Http.Headers;
using System.Net.Http.Json;
using System.Text.Json;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.DependencyInjection;
using Rapportino.Api.Data;

namespace Rapportino.Api.Tests;

[Collection("api")]
public class AccountTests(ApiFactory f)
{
    private static object Person(string phone, string? email = null, string password = "lozinka-123", string occupation = "electrician", string name = "Марко Илиев") =>
        new { fullName = name, phone, email, password, occupation };

    private Task<HttpResponseMessage> Register(object person) => f.CreateClient().PostAsJsonAsync("/api/account/register", person);

    private Task<HttpResponseMessage> LogIn(string login, string password) =>
        f.CreateClient().PostAsJsonAsync("/api/account/login", new { login, password });

    private static async Task<JsonElement> Json(HttpResponseMessage r) => await r.Content.ReadFromJsonAsync<JsonElement>();
    private static async Task<string?> ErrorOf(HttpResponseMessage r) => (await Json(r)).GetProperty("error").GetString();

    private async Task<HttpClient> With(HttpResponseMessage loggedIn)
    {
        Assert.Equal(HttpStatusCode.OK, loggedIn.StatusCode);
        var c = f.CreateClient();
        c.DefaultRequestHeaders.Authorization = new AuthenticationHeaderValue("Bearer", (await Json(loggedIn)).GetProperty("token").GetString());
        return c;
    }

    [Theory]
    [InlineData("070 123 456", "+38970123456")]
    [InlineData("070/123-456", "+38970123456")]
    [InlineData("+389 70 123 456", "+38970123456")]
    [InlineData("+389 (0)70 123 456", "+38970123456")]
    [InlineData("00389 70 123456", "+38970123456")]
    [InlineData("38970123456", "+38970123456")]
    [InlineData("70123456", "+38970123456")]
    [InlineData("+386 40 123 456", "+38640123456")]
    [InlineData("070 123", null)]
    [InlineData("070 123 4567", null)]
    [InlineData("Марко", null)]
    [InlineData("", null)]
    [InlineData(null, null)]
    public void The_same_number_is_the_same_account_however_it_is_typed(string? typed, string? expected)
    {
        Assert.Equal(expected, Accounts.NormalizePhone(typed));
    }

    [Fact]
    public async Task Register_then_log_in_by_number_or_email()
    {
        var phone = await With(await Register(Person("071 000 001", " Marko@Example.com ")));
        var me = await phone.GetFromJsonAsync<JsonElement>("/api/account");
        Assert.Equal("Марко Илиев", me.GetProperty("fullName").GetString());
        Assert.Equal("+38971000001", me.GetProperty("phone").GetString());
        Assert.Equal("marko@example.com", me.GetProperty("email").GetString());

        foreach (var login in new[] { "071/000-001", "+389 71 000 001", "marko@example.com", "MARKO@example.com" })
            Assert.Equal(HttpStatusCode.OK, (await LogIn(login, "lozinka-123")).StatusCode);

        var wrong = await LogIn("071 000 001", "lozinka-124");
        Assert.Equal(HttpStatusCode.BadRequest, wrong.StatusCode);
        Assert.Equal("wrong_login", await ErrorOf(wrong));
        Assert.Equal("wrong_login", await ErrorOf(await LogIn("071 999 999", "lozinka-123"))); // does not say which part is wrong
    }

    [Fact]
    public async Task Email_can_be_left_out_by_more_than_one_person()
    {
        Assert.Equal(HttpStatusCode.OK, (await Register(Person("071 000 010"))).StatusCode);
        Assert.Equal(HttpStatusCode.OK, (await Register(Person("071 000 011", ""))).StatusCode);
    }

    [Fact]
    public async Task A_number_or_email_can_be_used_once()
    {
        await Register(Person("071 000 020", "taken@example.com"));
        Assert.Equal("phone_taken", await ErrorOf(await Register(Person("+38971000020"))));
        Assert.Equal("email_taken", await ErrorOf(await Register(Person("071 000 021", "Taken@example.com"))));
    }

    [Theory]
    [InlineData("name_invalid", " ", "071 000 030", null, "lozinka-123", "electrician")]
    [InlineData("phone_invalid", "Марко", "12", null, "lozinka-123", "electrician")]
    [InlineData("email_invalid", "Марко", "071 000 030", "marko@", "lozinka-123", "electrician")]
    [InlineData("password_invalid", "Марко", "071 000 030", null, "kratka", "electrician")]
    [InlineData("occupation_invalid", "Марко", "071 000 030", null, "lozinka-123", "astronaut")]
    public async Task Bad_fields_are_named(string error, string name, string phone, string? email, string password, string occupation)
    {
        var res = await Register(Person(phone, email, password, occupation, name));
        Assert.Equal(HttpStatusCode.BadRequest, res.StatusCode);
        Assert.Equal(error, await ErrorOf(res));
    }

    [Fact]
    public async Task Log_out_ends_only_this_phone()
    {
        var first = await With(await Register(Person("071 000 040")));
        var second = await With(await LogIn("071 000 040", "lozinka-123"));

        Assert.Equal(HttpStatusCode.NoContent, (await first.PostAsync("/api/account/logout", null)).StatusCode);
        Assert.Equal(HttpStatusCode.Unauthorized, (await first.GetAsync("/api/account")).StatusCode);
        Assert.Equal(HttpStatusCode.OK, (await second.GetAsync("/api/account")).StatusCode);
    }

    [Fact]
    public async Task Too_many_wrong_passwords_lock_the_account_for_a_while()
    {
        await Register(Person("071 000 050"));
        for (var i = 0; i < 10; i++) await LogIn("071 000 050", "wrong-password");

        var res = await LogIn("071 000 050", "lozinka-123");
        Assert.Equal(HttpStatusCode.TooManyRequests, res.StatusCode);
        Assert.Equal("too_many_attempts", await ErrorOf(res));
    }

    [Fact]
    public async Task Password_reset_gives_a_new_password_and_logs_out_every_phone()
    {
        var phone = await With(await Register(Person("071 000 060")));
        var id = (await phone.GetFromJsonAsync<JsonElement>("/api/account")).GetProperty("id").GetGuid();

        Assert.Equal(HttpStatusCode.Unauthorized, (await phone.PostAsync($"/admin/electricians/{id}/reset-password", null)).StatusCode);
        var res = await f.Admin().PostAsync($"/admin/electricians/{id}/reset-password", null);
        var password = (await Json(res)).GetProperty("password").GetString()!;

        Assert.Equal(HttpStatusCode.Unauthorized, (await phone.GetAsync("/api/account")).StatusCode);
        Assert.Equal("wrong_login", await ErrorOf(await LogIn("071 000 060", "lozinka-123")));
        Assert.Equal(HttpStatusCode.OK, (await LogIn("071 000 060", password)).StatusCode);
    }

    [Fact]
    public async Task Passwords_and_tokens_are_never_stored_or_listed()
    {
        var res = await Register(Person("071 000 070", password: "tajna-lozinka"));
        var token = (await Json(res)).GetProperty("token").GetString()!;

        await using var scope = f.Services.CreateAsyncScope();
        var db = scope.ServiceProvider.GetRequiredService<AppDb>();
        var e = await db.Electricians.SingleAsync(x => x.Phone == "+38971000070");
        Assert.DoesNotContain("tajna-lozinka", e.PasswordHash);
        Assert.DoesNotContain(await db.Sessions.Select(s => s.TokenHash).ToListAsync(), h => h == token);

        var list = await f.Admin().GetStringAsync("/admin/electricians");
        Assert.Contains("+38971000070", list);
        Assert.DoesNotContain("password", list, StringComparison.OrdinalIgnoreCase);
    }
}
