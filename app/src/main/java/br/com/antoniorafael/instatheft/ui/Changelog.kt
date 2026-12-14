package br.com.antoniorafael.instatheft.ui

import androidx.annotation.ArrayRes
import br.com.antoniorafael.instatheft.R

/**
 * Histórico de versões exibido em "Sobre". Ao lançar uma versão:
 *  1. rode scripts/bump-version.ps1;
 *  2. adicione a entrada aqui (mais nova primeiro) e o string-array em values/ e values-en/;
 *  3. atualize o CHANGELOG.md.
 */
data class ChangelogEntry(val version: String, val date: String, @param:ArrayRes val notes: Int)

val CHANGELOG = listOf(
    ChangelogEntry("1.13.1", "2026-12-14", R.array.changelog_1_13_1),
    ChangelogEntry("1.13.0", "2026-12-14", R.array.changelog_1_13_0),
    ChangelogEntry("1.12.1", "2026-12-14", R.array.changelog_1_12_1),
    ChangelogEntry("1.12.0", "2026-12-14", R.array.changelog_1_12_0),
    ChangelogEntry("1.11.7", "2026-12-09", R.array.changelog_1_11_7),
    ChangelogEntry("1.11.6", "2026-12-09", R.array.changelog_1_11_6),
    ChangelogEntry("1.11.5", "2026-12-09", R.array.changelog_1_11_5),
    ChangelogEntry("1.11.4", "2026-12-09", R.array.changelog_1_11_4),
    ChangelogEntry("1.11.3", "2026-12-05", R.array.changelog_1_11_3),
    ChangelogEntry("1.11.2", "2026-12-05", R.array.changelog_1_11_2),
    ChangelogEntry("1.11.1", "2026-12-04", R.array.changelog_1_11_1),
    ChangelogEntry("1.11.0", "2026-12-04", R.array.changelog_1_11_0),
    ChangelogEntry("1.10.6", "2026-12-04", R.array.changelog_1_10_6),
    ChangelogEntry("1.10.5", "2026-12-04", R.array.changelog_1_10_5),
    ChangelogEntry("1.10.4", "2026-12-04", R.array.changelog_1_10_4),
    ChangelogEntry("1.10.3", "2026-12-04", R.array.changelog_1_10_3),
    ChangelogEntry("1.10.2", "2026-12-04", R.array.changelog_1_10_2),
    ChangelogEntry("1.10.1", "2026-12-04", R.array.changelog_1_10_1),
    ChangelogEntry("1.10.0", "2026-12-04", R.array.changelog_1_10_0),
    ChangelogEntry("1.9.1", "2026-12-04", R.array.changelog_1_9_1),
    ChangelogEntry("1.9.0", "2026-12-04", R.array.changelog_1_9_0),
    ChangelogEntry("1.8.0", "2026-12-04", R.array.changelog_1_8_0),
    ChangelogEntry("1.7.0", "2026-12-04", R.array.changelog_1_7_0),
    ChangelogEntry("1.6.0", "2026-12-04", R.array.changelog_1_6_0),
    ChangelogEntry("1.5.0", "2026-12-04", R.array.changelog_1_5_0),
    ChangelogEntry("1.4.0", "2026-12-04", R.array.changelog_1_4_0),
    ChangelogEntry("1.3.6", "2026-12-03", R.array.changelog_1_3_6),
    ChangelogEntry("1.3.5", "2026-12-03", R.array.changelog_1_3_5),
    ChangelogEntry("1.3.4", "2026-12-03", R.array.changelog_1_3_4),
    ChangelogEntry("1.3.3", "2026-12-03", R.array.changelog_1_3_3),
    ChangelogEntry("1.3.2", "2026-12-03", R.array.changelog_1_3_2),
    ChangelogEntry("1.3.1", "2026-12-03", R.array.changelog_1_3_1),
    ChangelogEntry("1.3.0", "2026-12-03", R.array.changelog_1_3_0),
    ChangelogEntry("1.2.0", "2026-12-03", R.array.changelog_1_2_0),
    ChangelogEntry("1.1.6", "2026-12-03", R.array.changelog_1_1_6),
    ChangelogEntry("1.1.5", "2026-12-03", R.array.changelog_1_1_5),
    ChangelogEntry("1.1.4", "2026-12-03", R.array.changelog_1_1_4),
    ChangelogEntry("1.1.3", "2026-12-03", R.array.changelog_1_1_3),
    ChangelogEntry("1.1.2", "2026-12-03", R.array.changelog_1_1_2),
    ChangelogEntry("1.1.1", "2026-12-03", R.array.changelog_1_1_1),
    ChangelogEntry("1.1.0", "2026-12-03", R.array.changelog_1_1_0),
    ChangelogEntry("1.0.1", "2026-12-03", R.array.changelog_1_0_1),
    ChangelogEntry("1.0.0", "2026-12-03", R.array.changelog_1_0_0),
)
