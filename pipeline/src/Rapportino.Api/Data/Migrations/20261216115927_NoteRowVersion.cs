using Microsoft.EntityFrameworkCore.Migrations;

#nullable disable

namespace Rapportino.Api.Data.Migrations
{
    /// <inheritdoc />
    public partial class NoteRowVersion : Migration
    {
        /// <inheritdoc />
        protected override void Up(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.AddColumn<uint>(
                name: "xmin",
                table: "voice_notes",
                type: "xid",
                rowVersion: true,
                nullable: false,
                defaultValue: 0u);
        }

        /// <inheritdoc />
        protected override void Down(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.DropColumn(
                name: "xmin",
                table: "voice_notes");
        }
    }
}
