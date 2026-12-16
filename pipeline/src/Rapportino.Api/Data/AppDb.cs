using Microsoft.EntityFrameworkCore;

namespace Rapportino.Api.Data;

public sealed class Electrician
{
    public Guid Id { get; set; } = Guid.NewGuid();
    public required string Name { get; set; }

    /// <summary>Always +&lt;country&gt;&lt;number&gt;, see <see cref="Accounts.NormalizePhone"/>.</summary>
    public required string Phone { get; set; }

    /// <summary>Optional, lower case.</summary>
    public string? Email { get; set; }

    /// <summary>One of <see cref="Accounts.Occupations"/>.</summary>
    public required string Occupation { get; set; }

    public string PasswordHash { get; set; } = "";
    public int FailedLogins { get; set; }
    public DateTimeOffset? LockedUntil { get; set; }

    public DateTimeOffset CreatedAt { get; set; } = DateTimeOffset.UtcNow;
}

/// <summary>One logged-in phone. It stays logged in until log out or a password reset.</summary>
public sealed class Session
{
    public Guid Id { get; set; } = Guid.NewGuid();
    public Guid ElectricianId { get; set; }
    public Electrician? Electrician { get; set; }

    /// <summary>SHA-256 of the phone's token. The token itself is sent once and never stored.</summary>
    public required string TokenHash { get; set; }

    public DateTimeOffset CreatedAt { get; set; } = DateTimeOffset.UtcNow;
}

/// <summary>Someone the electrician works for. Only his own account sees it.</summary>
public sealed class Client
{
    /// <summary>Made by the phone, so a client can be added without signal.</summary>
    public Guid Id { get; set; }
    public Guid ElectricianId { get; set; }
    public Electrician? Electrician { get; set; }

    public required string Name { get; set; }
    public string? Address { get; set; }
    public string? Phone { get; set; }

    public DateTimeOffset CreatedAt { get; set; } = DateTimeOffset.UtcNow;
}

public enum NoteStatus
{
    /// <summary>Audio is on the server, no transcript yet.</summary>
    Received,
    /// <summary>Transcript saved, audio deleted. Waiting for extraction.</summary>
    Transcribed,
    /// <summary>Draft report ready. A person must check it.</summary>
    ReadyForReview,
    /// <summary>Checked by a person and visible on the phone.</summary>
    Approved,
    /// <summary>The electrician tapped "Correct".</summary>
    Confirmed,
}

public sealed class VoiceNote
{
    public Guid Id { get; set; } = Guid.NewGuid();
    public Guid ElectricianId { get; set; }
    public Electrician? Electrician { get; set; }

    /// <summary>Chosen before recording. Null for notes from before there was a client list.</summary>
    public Guid? ClientId { get; set; }
    public Client? Client { get; set; }

    /// <summary>The phone's file name (note-&lt;millis&gt;_&lt;client&gt;.m4a). Makes uploads safe to retry.</summary>
    public required string ClientRef { get; set; }

    public DateTimeOffset ReceivedAt { get; set; } = DateTimeOffset.UtcNow;
    public NoteStatus Status { get; set; } = NoteStatus.Received;

    /// <summary>Null once the audio is deleted (right after transcription).</summary>
    public string? AudioPath { get; set; }

    /// <summary>The work day the report is for. Set with the draft; all of a day's notes make one report.</summary>
    public DateOnly? Day { get; set; }

    public string? Transcript { get; set; }
    public string? ExtractionJson { get; set; }

    /// <summary>Automatic step failures. The worker stops retrying at <see cref="MaxAttempts"/>.</summary>
    public int Attempts { get; set; }
    public string? Error { get; set; }

    public DateTimeOffset? ApprovedAt { get; set; }
    public DateTimeOffset? ConfirmedAt { get; set; }

    public const int MaxAttempts = 3;
}

public sealed class AppDb(DbContextOptions<AppDb> options) : DbContext(options)
{
    public DbSet<Electrician> Electricians => Set<Electrician>();
    public DbSet<Session> Sessions => Set<Session>();
    public DbSet<Client> Clients => Set<Client>();
    public DbSet<VoiceNote> VoiceNotes => Set<VoiceNote>();

    protected override void OnModelCreating(ModelBuilder b)
    {
        b.Entity<Electrician>(e =>
        {
            e.ToTable("electricians");
            e.HasIndex(x => x.Phone).IsUnique();
            e.HasIndex(x => x.Email).IsUnique();
        });

        b.Entity<Session>(e =>
        {
            e.ToTable("sessions");
            e.HasIndex(x => x.TokenHash).IsUnique();
        });

        b.Entity<Client>(e =>
        {
            e.ToTable("clients");
            e.Property(x => x.Id).ValueGeneratedNever();
        });

        b.Entity<VoiceNote>(e =>
        {
            e.HasOne(x => x.Client).WithMany().OnDelete(DeleteBehavior.Restrict);
            e.ToTable("voice_notes");
            e.Property(x => x.Status).HasConversion<string>();
            e.Property(x => x.ExtractionJson).HasColumnType("jsonb");
            e.HasIndex(x => new { x.ElectricianId, x.ClientRef }).IsUnique();
            e.HasIndex(x => x.Status);
            e.HasIndex(x => new { x.ElectricianId, x.Day });
            // Postgres' own row version: a save is refused if the row changed since it was read.
            e.Property<uint>("xmin").IsRowVersion();
        });
    }
}
