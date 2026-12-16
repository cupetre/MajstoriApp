using System;
using Microsoft.EntityFrameworkCore.Migrations;

#nullable disable

namespace Rapportino.Api.Data.Migrations
{
    /// <inheritdoc />
    public partial class Accounts : Migration
    {
        /// <inheritdoc />
        protected override void Up(MigrationBuilder migrationBuilder)
        {
            // A phone's token and a phone number are different things: drop one, add the other.
            migrationBuilder.DropIndex(name: "IX_electricians_TokenHash", table: "electricians");
            migrationBuilder.DropColumn(name: "TokenHash", table: "electricians");
            migrationBuilder.AddColumn<string>(name: "Phone", table: "electricians", type: "text", nullable: false, defaultValue: "");
            migrationBuilder.Sql("UPDATE electricians SET \"Phone\" = \"Id\"::text;"); // unique placeholder for accounts from before
            migrationBuilder.CreateIndex(name: "IX_electricians_Phone", table: "electricians", column: "Phone", unique: true);

            migrationBuilder.AddColumn<string>(
                name: "Email",
                table: "electricians",
                type: "text",
                nullable: true);

            migrationBuilder.AddColumn<int>(
                name: "FailedLogins",
                table: "electricians",
                type: "integer",
                nullable: false,
                defaultValue: 0);

            migrationBuilder.AddColumn<DateTimeOffset>(
                name: "LockedUntil",
                table: "electricians",
                type: "timestamp with time zone",
                nullable: true);

            migrationBuilder.AddColumn<string>(
                name: "Occupation",
                table: "electricians",
                type: "text",
                nullable: false,
                defaultValue: "electrician");

            migrationBuilder.AddColumn<string>(
                name: "PasswordHash",
                table: "electricians",
                type: "text",
                nullable: false,
                defaultValue: "");

            migrationBuilder.CreateTable(
                name: "sessions",
                columns: table => new
                {
                    Id = table.Column<Guid>(type: "uuid", nullable: false),
                    ElectricianId = table.Column<Guid>(type: "uuid", nullable: false),
                    TokenHash = table.Column<string>(type: "text", nullable: false),
                    CreatedAt = table.Column<DateTimeOffset>(type: "timestamp with time zone", nullable: false)
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_sessions", x => x.Id);
                    table.ForeignKey(
                        name: "FK_sessions_electricians_ElectricianId",
                        column: x => x.ElectricianId,
                        principalTable: "electricians",
                        principalColumn: "Id",
                        onDelete: ReferentialAction.Cascade);
                });

            migrationBuilder.CreateIndex(
                name: "IX_electricians_Email",
                table: "electricians",
                column: "Email",
                unique: true);

            migrationBuilder.CreateIndex(
                name: "IX_sessions_ElectricianId",
                table: "sessions",
                column: "ElectricianId");

            migrationBuilder.CreateIndex(
                name: "IX_sessions_TokenHash",
                table: "sessions",
                column: "TokenHash",
                unique: true);
        }

        /// <inheritdoc />
        protected override void Down(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.DropTable(
                name: "sessions");

            migrationBuilder.DropIndex(
                name: "IX_electricians_Email",
                table: "electricians");

            migrationBuilder.DropColumn(
                name: "Email",
                table: "electricians");

            migrationBuilder.DropColumn(
                name: "FailedLogins",
                table: "electricians");

            migrationBuilder.DropColumn(
                name: "LockedUntil",
                table: "electricians");

            migrationBuilder.DropColumn(
                name: "Occupation",
                table: "electricians");

            migrationBuilder.DropColumn(
                name: "PasswordHash",
                table: "electricians");

            // A phone's token and a phone number are different things: drop one, add the other.
            migrationBuilder.DropIndex(name: "IX_electricians_Phone", table: "electricians");
            migrationBuilder.DropColumn(name: "Phone", table: "electricians");
            migrationBuilder.AddColumn<string>(name: "TokenHash", table: "electricians", type: "text", nullable: false, defaultValue: "");
            migrationBuilder.Sql("UPDATE electricians SET \"TokenHash\" = \"Id\"::text;"); // unique placeholder for accounts from before
            migrationBuilder.CreateIndex(name: "IX_electricians_TokenHash", table: "electricians", column: "TokenHash", unique: true);
        }
    }
}
