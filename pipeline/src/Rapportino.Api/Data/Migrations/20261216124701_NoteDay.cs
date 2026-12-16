using System;
using Microsoft.EntityFrameworkCore.Migrations;

#nullable disable

namespace Rapportino.Api.Data.Migrations
{
    /// <inheritdoc />
    public partial class NoteDay : Migration
    {
        /// <inheritdoc />
        protected override void Up(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.AddColumn<DateOnly>(
                name: "Day",
                table: "voice_notes",
                type: "date",
                nullable: true);

            // Drafts and reports from before this column: the day in the report, else the day it was recorded.
            migrationBuilder.Sql("""
                UPDATE voice_notes
                SET "Day" = COALESCE(("ExtractionJson"->>'date')::date, ("ReceivedAt" AT TIME ZONE 'Europe/Skopje')::date)
                WHERE "ExtractionJson" IS NOT NULL;
                """);

            migrationBuilder.CreateIndex(
                name: "IX_voice_notes_ElectricianId_Day",
                table: "voice_notes",
                columns: new[] { "ElectricianId", "Day" });
        }

        /// <inheritdoc />
        protected override void Down(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.DropIndex(
                name: "IX_voice_notes_ElectricianId_Day",
                table: "voice_notes");

            migrationBuilder.DropColumn(
                name: "Day",
                table: "voice_notes");
        }
    }
}
