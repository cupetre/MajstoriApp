using System;
using Microsoft.EntityFrameworkCore.Migrations;

#nullable disable

namespace Rapportino.Api.Data.Migrations
{
    /// <inheritdoc />
    public partial class Initial : Migration
    {
        /// <inheritdoc />
        protected override void Up(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.CreateTable(
                name: "electricians",
                columns: table => new
                {
                    Id = table.Column<Guid>(type: "uuid", nullable: false),
                    Name = table.Column<string>(type: "text", nullable: false),
                    TokenHash = table.Column<string>(type: "text", nullable: false),
                    CreatedAt = table.Column<DateTimeOffset>(type: "timestamp with time zone", nullable: false)
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_electricians", x => x.Id);
                });

            migrationBuilder.CreateTable(
                name: "voice_notes",
                columns: table => new
                {
                    Id = table.Column<Guid>(type: "uuid", nullable: false),
                    ElectricianId = table.Column<Guid>(type: "uuid", nullable: false),
                    ClientRef = table.Column<string>(type: "text", nullable: false),
                    ReceivedAt = table.Column<DateTimeOffset>(type: "timestamp with time zone", nullable: false),
                    Status = table.Column<string>(type: "text", nullable: false),
                    AudioPath = table.Column<string>(type: "text", nullable: true),
                    Transcript = table.Column<string>(type: "text", nullable: true),
                    ExtractionJson = table.Column<string>(type: "jsonb", nullable: true),
                    Attempts = table.Column<int>(type: "integer", nullable: false),
                    Error = table.Column<string>(type: "text", nullable: true),
                    ApprovedAt = table.Column<DateTimeOffset>(type: "timestamp with time zone", nullable: true),
                    ConfirmedAt = table.Column<DateTimeOffset>(type: "timestamp with time zone", nullable: true)
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_voice_notes", x => x.Id);
                    table.ForeignKey(
                        name: "FK_voice_notes_electricians_ElectricianId",
                        column: x => x.ElectricianId,
                        principalTable: "electricians",
                        principalColumn: "Id",
                        onDelete: ReferentialAction.Cascade);
                });

            migrationBuilder.CreateIndex(
                name: "IX_electricians_TokenHash",
                table: "electricians",
                column: "TokenHash",
                unique: true);

            migrationBuilder.CreateIndex(
                name: "IX_voice_notes_ElectricianId_ClientRef",
                table: "voice_notes",
                columns: new[] { "ElectricianId", "ClientRef" },
                unique: true);

            migrationBuilder.CreateIndex(
                name: "IX_voice_notes_Status",
                table: "voice_notes",
                column: "Status");
        }

        /// <inheritdoc />
        protected override void Down(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.DropTable(
                name: "voice_notes");

            migrationBuilder.DropTable(
                name: "electricians");
        }
    }
}
