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

## Abilities

- Dodge (X): switch between active and passive variants. Active dodge grants 1.5 seconds of invulnerability, blocks up to three incoming hits, and reduces its 15-second cooldown on successful blocks. Balanced mode spends 3 shared energy; Overpowered mode is free. If balanced-mode energy is insufficient, the cooldown becomes 22.5 seconds.
- Passive Dodge: automatically blocks incoming damage by damage tier (3/5/8/10 energy). Energy capacity is 10 and regenerates at 0.25 per second after five seconds without incoming damage. Fall and fire damage are included; void damage is excluded.
- Flight Wing (Z): energy-limited jet-assisted flight; R triggers a dash.
- Restore (C): restore health with a cooldown.
- Invisibility (V): temporary invisibility and speed boost, cancelled by attacking.
- Shield (B): temporary absorption hearts.
- Rewind (N): temporary snapshot of health and beneficial effects.
- Thunder (M): a fixed 15×15 ground field for 30 seconds. Non-player living entities in the field take 4 damage per second, receive glowing, and have movement speed reduced by 80%. Players in the field receive Strength III, Speed III, Haste III, and Regeneration II. Cooldown: 120 seconds.
- Teleport (P): aim at a block within a 50×50 horizontal area and press P. After a 3-second cast, teleport to a safe position above the selected block; a 3-second recovery follows. Cooldown: 95 seconds.

Press G to open settings. Every skill can be independently enabled or disabled, and the dodge variant can be switched there. Default keybinds can be changed in Minecraft's Controls menu.

The build pipeline verifies compilation and packages the mod. In-game behavior still needs testing in a Minecraft 26.3 / NeoForge 26.3.0.118 client and dedicated server.
