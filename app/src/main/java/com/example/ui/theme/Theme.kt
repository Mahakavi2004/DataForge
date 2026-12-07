package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
  primary = DarkEmerald,
  onPrimary = DarkOnEmerald,
  primaryContainer = DarkEmeraldContainer,
  onPrimaryContainer = DarkMintText,
  secondary = DarkSapphire,
  onSecondary = DarkOnSapphire,
  secondaryContainer = DarkSapphireContainer,
  onSecondaryContainer = DarkSkyText,
  tertiary = DarkForest,
  onTertiary = DarkOnEmerald,
  background = DarkBackground,
  onBackground = DarkOnSurface,
  surface = DarkSurface,
  onSurface = DarkOnSurface,
  surfaceVariant = DarkSurfaceVariant,
  onSurfaceVariant = DarkOnSurfaceVariant,
  outline = DarkOutline,
  outlineVariant = DarkSurfaceVariant,
  error = Color(0xFFF87171),
  onError = Color(0xFF450A0A),
)

private val LightColorScheme = lightColorScheme(
  primary = EmeraldTeal,
  onPrimary = Color.White,
  primaryContainer = MintContainer,
  onPrimaryContainer = MintOnContainer,
  secondary = SapphireBlue,
  onSecondary = Color.White,
  secondaryContainer = SkyContainer,
  onSecondaryContainer = SkyOnContainer,
  tertiary = ForestEmerald,
  onTertiary = Color.White,
  tertiaryContainer = ForestContainer,
  onTertiaryContainer = ForestOnContainer,
  background = LightBackground,
  onBackground = LightOnSurface,
  surface = LightSurface,
  onSurface = LightOnSurface,
  surfaceVariant = LightSurfaceVariant,
  onSurfaceVariant = LightOnSurfaceVariant,
  outline = LightOutline,
  outlineVariant = LightOutlineVariant,
  error = ErrorCrimson,
  onError = Color.White,
  errorContainer = ErrorContainerLight,
  onErrorContainer = Color(0xFF7F1D1D),
)

val DataForgeShapes = Shapes(
  small = RoundedCornerShape(8.dp),
  medium = RoundedCornerShape(14.dp),
  large = RoundedCornerShape(20.dp),
)

@Composable
fun DataForgeTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

  MaterialTheme(
    colorScheme = colorScheme,
    typography = Typography,
    shapes = DataForgeShapes,
    content = content,
  )
}
