package dev.pgrazor.spoof.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.pgrazor.spoof.SpooferState

// One composable per Phase U screen. No screen owns state.

@Composable
fun HudScreen(state: SpooferState): Unit = TODO("S0 overlay HUD")

@Preview
@Composable
private fun HudScreenPreview(): Unit = HudScreen(SpooferState())

@Composable
fun QuickMenuScreen(state: SpooferState): Unit = TODO("S1 quick menu")

@Preview
@Composable
private fun QuickMenuScreenPreview(): Unit = QuickMenuScreen(SpooferState())

@Composable
fun MapScreen(state: SpooferState): Unit = TODO("S2 map")

@Preview
@Composable
private fun MapScreenPreview(): Unit = MapScreen(SpooferState())

@Composable
fun TeleportScreen(state: SpooferState): Unit = TODO("S3 teleport")

@Preview
@Composable
private fun TeleportScreenPreview(): Unit = TeleportScreen(SpooferState())

@Composable
fun RadarScreen(state: SpooferState): Unit = TODO("S4 radar")

@Preview
@Composable
private fun RadarScreenPreview(): Unit = RadarScreen(SpooferState())

@Composable
fun CooldownScreen(state: SpooferState): Unit = TODO("S5 cooldown")

@Preview
@Composable
private fun CooldownScreenPreview(): Unit = CooldownScreen(SpooferState())

@Composable
fun AutomationScreen(state: SpooferState): Unit = TODO("S6 automation")

@Preview
@Composable
private fun AutomationScreenPreview(): Unit = AutomationScreen(SpooferState())

@Composable
fun RouteDetailScreen(state: SpooferState): Unit = TODO("S6-D route detail")

@Preview
@Composable
private fun RouteDetailScreenPreview(): Unit = RouteDetailScreen(SpooferState())

@Composable
fun FeedsScreen(state: SpooferState): Unit = TODO("S7 feeds")

@Preview
@Composable
private fun FeedsScreenPreview(): Unit = FeedsScreen(SpooferState())

@Composable
fun SettingsScreen(state: SpooferState): Unit = TODO("S8 settings")

@Preview
@Composable
private fun SettingsScreenPreview(): Unit = SettingsScreen(SpooferState())
