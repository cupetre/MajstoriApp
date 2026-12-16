using System;
using Microsoft.EntityFrameworkCore.Migrations;

#nullable disable

namespace Rapportino.Api.Data.Migrations
{
    /// <inheritdoc />
    public partial class Clients : Migration
    {
        /// <inheritdoc />
        protected override void Up(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.AddColumn<Guid>(
                name: "ClientId",
                table: "voice_notes",
                type: "uuid",
                nullable: true);

            migrationBuilder.CreateTable(
                name: "clients",
                columns: table => new
                {
                    Id = table.Column<Guid>(type: "uuid", nullable: false),
                    ElectricianId = table.Column<Guid>(type: "uuid", nullable: false),
                    Name = table.Column<string>(type: "text", nullable: false),
                    Address = table.Column<string>(type: "text", nullable: true),
                    Phone = table.Column<string>(type: "text", nullable: true),
                    CreatedAt = table.Column<DateTimeOffset>(type: "timestamp with time zone", nullable: false)
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_clients", x => x.Id);
                    table.ForeignKey(
                        name: "FK_clients_electricians_ElectricianId",
                        column: x => x.ElectricianId,
                        principalTable: "electricians",
                        principalColumn: "Id",
                        onDelete: ReferentialAction.Cascade);
                });

            migrationBuilder.CreateIndex(
                name: "IX_voice_notes_ClientId",
                table: "voice_notes",
                column: "ClientId");

            migrationBuilder.CreateIndex(
                name: "IX_clients_ElectricianId",
                table: "clients",
                column: "ElectricianId");

            migrationBuilder.AddForeignKey(
                name: "FK_voice_notes_clients_ClientId",
                table: "voice_notes",
                column: "ClientId",
                principalTable: "clients",
                principalColumn: "Id",
                onDelete: ReferentialAction.Restrict);
        }

        /// <inheritdoc />
        protected override void Down(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.DropForeignKey(
                name: "FK_voice_notes_clients_ClientId",
                table: "voice_notes");

            migrationBuilder.DropTable(
                name: "clients");

            migrationBuilder.DropIndex(
                name: "IX_voice_notes_ClientId",
                table: "voice_notes");

            migrationBuilder.DropColumn(
                name: "ClientId",
                table: "voice_notes");
        }
    }
}
