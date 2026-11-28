# SkillCraft

A configurable ability mod for Minecraft 26.3 using NeoForge.

## Development

- Minecraft: 26.3
- NeoForge: 26.3.0.118
- Java: 25
- Build system: Gradle 9.2.1 + ModDevGradle 2.0.148

## Cloud build

GitHub Actions builds the project on every push and pull request. You can also start a build manually from **Actions → Build SkillCraft → Run workflow**.

When a build succeeds, download the JAR from the workflow run's **Artifacts** section.

## Planned abilities

- Dodge: backward burst and a short invulnerability window.
- Flight Wing: energy-limited jet-assisted flight, with fall damage based on landing speed.
- Restore: restore health with a cooldown.
- Invisibility: temporary invisibility and speed boost, cancelled by attacking.
- Shield: temporary absorption hearts.
- Rewind: temporary snapshot of health and beneficial effects.

The initial commit establishes the NeoForge project and cloud build pipeline. Ability implementations will be added and tested incrementally.
