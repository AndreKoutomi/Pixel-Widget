package com.pixelclock.studio.model

import androidx.annotation.FontRes
import androidx.compose.ui.graphics.Color
import com.pixelclock.studio.R
import com.pixelclock.studio.weather.WeatherUnit
import kotlinx.serialization.Serializable

@Serializable
enum class FontGroup(val label: String) {
  ALL("Toutes"),
  GEOMETRIC("Géométrique"),
  DISPLAY("Affiche"),
  CONDENSED("Condensée"),
  ROUNDED("Arrondie"),
  FUN("Fun"),
  FANTASY("Fantaisie"),
}

@Serializable
enum class ClockFont(
  val label: String,
  val category: String,
  val group: FontGroup,
  @param:FontRes val fontRes: Int,
  val isVariableWeight: Boolean = true,
) {
  OUTFIT("Outfit", "Géométrique Pixel", FontGroup.GEOMETRIC, R.font.font_outfit, true),
  INTER("Inter", "Néo-Grotesque", FontGroup.GEOMETRIC, R.font.font_inter, true),
  PLUS_JAKARTA("Plus Jakarta", "Moderne pur", FontGroup.GEOMETRIC, R.font.font_plus_jakarta, true),
  ROBOTO("Roboto Flex", "Google Android", FontGroup.GEOMETRIC, R.font.font_roboto, true),
  DM_SANS("DM Sans", "Minimaliste", FontGroup.GEOMETRIC, R.font.font_dm_sans, true),
  LEXEND("Lexend", "Haute lisibilité", FontGroup.GEOMETRIC, R.font.font_lexend, true),
  MONTSERRAT("Montserrat", "Urbaine", FontGroup.GEOMETRIC, R.font.font_montserrat, true),
  POPPINS("Poppins", "Circulaire", FontGroup.ROUNDED, R.font.font_poppins, false),
  FREDOKA("Fredoka", "Bulle douce", FontGroup.ROUNDED, R.font.font_fredoka, true),
  RUBIK("Rubik", "Angles doux", FontGroup.ROUNDED, R.font.font_rubik, true),
  ARCHIVO_BLACK("Archivo Black", "Impact massif", FontGroup.DISPLAY, R.font.font_archivo_black, false),
  SPACE_GROTESK("Space Grotesk", "Tech éditorial", FontGroup.DISPLAY, R.font.font_space_grotesk, true),
  SYNE("Syne", "Art graphique", FontGroup.DISPLAY, R.font.font_syne, true),
  OSWALD("Oswald", "Haute serrée", FontGroup.CONDENSED, R.font.font_oswald, true),
  BARLOW_CONDENSED("Barlow Cond.", "Fine élancée", FontGroup.CONDENSED, R.font.font_barlow_condensed, false),
  BEBAS_NEUE("Bebas Neue", "Affiche haute", FontGroup.CONDENSED, R.font.font_bebas_neue, false),
  // --- 50 new Rounded, Fun & Fantasy Sans-Serif Fonts ---
  QUICKSAND("Quicksand", "Arrondie géométrique", FontGroup.ROUNDED, R.font.font_quicksand, false),
  NUNITO("Nunito", "Douce équilibrée", FontGroup.ROUNDED, R.font.font_nunito, false),
  VARELA_ROUND("Varela Round", "Ronde minimaliste", FontGroup.ROUNDED, R.font.font_varela_round, false),
  COMFORTAA("Comfortaa", "Ronde futuriste", FontGroup.ROUNDED, R.font.font_comfortaa, false),
  M_PLUS_ROUNDED("M PLUS Rounded", "Ronde japonaise", FontGroup.ROUNDED, R.font.font_m_plus_rounded, false),
  DOSIS("Dosis", "Ronde élancée", FontGroup.ROUNDED, R.font.font_dosis, false),
  BALOO_2("Baloo 2", "Bulle généreuse", FontGroup.ROUNDED, R.font.font_baloo_2, false),
  SNIGLET("Sniglet", "Ronde épaisse", FontGroup.ROUNDED, R.font.font_sniglet, false),
  VIGA("Viga", "Sans-serif adoucie", FontGroup.ROUNDED, R.font.font_viga, false),
  KANIT("Kanit", "Moderne adoucie", FontGroup.ROUNDED, R.font.font_kanit, false),
  SAIRA("Saira", "Tech arrondie", FontGroup.ROUNDED, R.font.font_saira, false),
  EXO_2("Exo 2", "Futuriste douce", FontGroup.ROUNDED, R.font.font_exo_2, false),
  CHIVO("Chivo", "Grotesque douce", FontGroup.ROUNDED, R.font.font_chivo, false),
  SIGNIKA("Signika", "Claire arrondie", FontGroup.ROUNDED, R.font.font_signika, false),
  ASAP("Asap", "Subtilement arrondie", FontGroup.ROUNDED, R.font.font_asap, false),
  JUA("Jua", "Ronde ludique", FontGroup.ROUNDED, R.font.font_jua, false),
  BUNGEE("Bungee", "Urbaine ludique", FontGroup.FUN, R.font.font_bungee, false),
  TITAN_ONE("Titan One", "Bulle pop", FontGroup.FUN, R.font.font_titan_one, false),
  BOOGALOO("Boogaloo", "Comics dynamique", FontGroup.FUN, R.font.font_boogaloo, false),
  LILITA_ONE("Lilita One", "Grasse joyeuse", FontGroup.FUN, R.font.font_lilita_one, false),
  LUCKIEST_GUY("Luckiest Guy", "BD rétro", FontGroup.FUN, R.font.font_luckiest_guy, false),
  CHEWY("Chewy", "Bonbon fun", FontGroup.FUN, R.font.font_chewy, false),
  COINY("Coiny", "Bulle épaisse", FontGroup.FUN, R.font.font_coiny, false),
  DYNAPUFF("DynaPuff", "Gonflée pop", FontGroup.FUN, R.font.font_dynapuff, false),
  BAGEL_FAT_ONE("Bagel Fat One", "Ultra ronde fun", FontGroup.FUN, R.font.font_bagel_fat_one, false),
  MODAK("Modak", "Ultra épaisse", FontGroup.FUN, R.font.font_modak, false),
  SIGMAR_ONE("Sigmar One", "Pop audacieuse", FontGroup.FUN, R.font.font_sigmar_one, false),
  CHANGO("Chango", "Large fun", FontGroup.FUN, R.font.font_chango, false),
  CARTER_ONE("Carter One", "Affiche fun", FontGroup.FUN, R.font.font_carter_one, false),
  BOWLBY_ONE_SC("Bowlby One", "Massive fun", FontGroup.FUN, R.font.font_bowlby_one_sc, false),
  RAMMETTO_ONE("Rammetto One", "Chunky rétro", FontGroup.FUN, R.font.font_rammetto_one, false),
  SHRIKHAND("Shrikhand", "Festive épaisse", FontGroup.FUN, R.font.font_shrikhand, false),
  SLACKEY("Slackey", "Cartoon fun", FontGroup.FUN, R.font.font_slackey, false),
  ORBITRON("Orbitron", "Sci-Fi géométrique", FontGroup.FANTASY, R.font.font_orbitron, false),
  AUDIOWIDE("Audiowide", "Cyber arrondie", FontGroup.FANTASY, R.font.font_audiowide, false),
  RIGHTEOUS("Righteous", "Rétro spatiale", FontGroup.FANTASY, R.font.font_righteous, false),
  RUSSO_ONE("Russo One", "Tech industrielle", FontGroup.FANTASY, R.font.font_russo_one, false),
  CHAKRA_PETCH("Chakra Petch", "Cyber angulaire", FontGroup.FANTASY, R.font.font_chakra_petch, false),
  SILKSCREEN("Silkscreen", "Pixel rétro", FontGroup.FANTASY, R.font.font_silkscreen, false),
  PRESS_START_2P("Press Start 2P", "Arcade 8-bit", FontGroup.FANTASY, R.font.font_press_start_2p, false),
  VT323("VT323", "Terminal rétro", FontGroup.FANTASY, R.font.font_vt323, false),
  RUBIK_BUBBLES("Rubik Bubbles", "Bulles fantaisie", FontGroup.FANTASY, R.font.font_rubik_bubbles, false),
  RUBIK_GLITCH("Rubik Glitch", "Effet glitch", FontGroup.FANTASY, R.font.font_rubik_glitch, false),
  RUBIK_ISO("Rubik Iso", "Isométrique 3D", FontGroup.FANTASY, R.font.font_rubik_iso, false),
  BUNGEE_SHADE("Bungee Shade", "Ombre 3D", FontGroup.FANTASY, R.font.font_bungee_shade, false),
  MONOTON("Monoton", "Néon multi-lignes", FontGroup.FANTASY, R.font.font_monoton, false),
  TOURNEY("Tourney", "Sport futuriste", FontGroup.FANTASY, R.font.font_tourney, false),
  MICHROMA("Michroma", "Spatiale large", FontGroup.FANTASY, R.font.font_michroma, false),
  SYNCOPATE("Syncopate", "Galactique épurée", FontGroup.FANTASY, R.font.font_syncopate, false),
  GRUPPO("Gruppo", "Moderne futuriste", FontGroup.FANTASY, R.font.font_gruppo, false),
}

@Serializable
enum class ClockOrientation(val label: String) {
  VERTICAL("Vertical"),
  HORIZONTAL("Horizontal"),
}

@Serializable
enum class ClockDateFormat(val label: String, val pattern: String) {
  SHORT("Court", "EEE d"),
  MEDIUM("Standard", "EEE d MMM"),
  LONG("Complet", "EEEE d MMMM"),
  NUMERIC("Numérique", "dd/MM/yyyy"),
  DAY_MONTH("Jour + mois", "dd MMM"),
}

@Serializable
enum class ClockBackgroundStyle(val label: String) {
  NONE("Transparent"),
  ROUNDED_CARD("Carte"),
  FROSTED_PILL("Pilule"),
  CIRCLE("Disque"),
}

@Serializable
enum class ClockAlignment(val label: String) {
  START("Gauche"),
  CENTER("Centré"),
  END("Droite"),
}

@Serializable
enum class ClockColonStyle(val label: String, val separator: String) {
  COLON("Deux-points", ":"),
  DOT("Point", "·"),
  SPACE("Espace", " "),
}

@Serializable
enum class MonetColorGroup(val label: String, val subtitle: String) {
  TONAL_SPOT("Équilibré", "Accent principal du fond d'écran"),
  EXPRESSIVE("Expressif", "Contraste audacieux Android 17"),
  VIBRANT("Vibrant", "Teintes saturées dynamiques"),
  FRUIT_SALAD("Bicolore", "Duo complémentaire heure & minutes"),
  SPRITZ("Pastel doux", "Nuances aériennes apaisées"),
  CONTENT("Fidèle au fond", "Extrait directement du fond actif"),
  MONOCHROME("Monochrome", "Neutres purs à haute lisibilité"),
  HIGH_CONTRAST("Contraste élevé", "Lisibilité maximale sur tout fond"),
}

@Serializable
enum class WidgetTapAction(val label: String) {
  SYSTEM_CLOCK("Horloge"),
  OPEN_STUDIO("Éditeur"),
  NONE("Aucune"),
}

@Serializable
enum class ClockStyle(
  val label: String,
  val shortLabel: String,
  val subtitle: String,
  val defaultFont: ClockFont,
  val defaultWeight: ClockWeight,
  val defaultShowDate: Boolean,
  val isAnalog: Boolean = false,
  val defaultOrientation: ClockOrientation = ClockOrientation.VERTICAL,
  val hasBuiltInWeather: Boolean = false,
) {
  PIXEL_NUMERAL(
    label = "Numéral",
    shortLabel = "Numéral",
    subtitle = "Chiffres géants bicolores inclinés",
    defaultFont = ClockFont.ARCHIVO_BLACK,
    defaultWeight = ClockWeight.BLACK,
    defaultShowDate = false,
  ),
  PIXEL_INFLATE(
    label = "Bulle",
    shortLabel = "Bulle",
    subtitle = "Chiffres arrondis en relief",
    defaultFont = ClockFont.FREDOKA,
    defaultWeight = ClockWeight.BOLD,
    defaultShowDate = false,
  ),
  PIXEL_CLASSIC(
    label = "Classique",
    shortLabel = "Classique",
    subtitle = "Empilée géométrique",
    defaultFont = ClockFont.OUTFIT,
    defaultWeight = ClockWeight.BOLD,
    defaultShowDate = true,
  ),
  PIXEL_WEATHER(
    label = "Météo",
    shortLabel = "Météo",
    subtitle = "Heure, date et météo",
    defaultFont = ClockFont.PLUS_JAKARTA,
    defaultWeight = ClockWeight.BOLD,
    defaultShowDate = true,
    hasBuiltInWeather = true,
  ),
  PIXEL_METRO(
    label = "Métro",
    shortLabel = "Métro",
    subtitle = "Découpe géométrique négative",
    defaultFont = ClockFont.SPACE_GROTESK,
    defaultWeight = ClockWeight.BLACK,
    defaultShowDate = false,
  ),
  PIXEL_TALL(
    label = "Haute",
    shortLabel = "Haute",
    subtitle = "Empilée condensée",
    defaultFont = ClockFont.OSWALD,
    defaultWeight = ClockWeight.BOLD,
    defaultShowDate = true,
  ),
  PIXEL_ANALOG_BOLD(
    label = "Analogique",
    shortLabel = "Analogique",
    subtitle = "Cadran 12·3·6·9 et aiguilles",
    defaultFont = ClockFont.RUBIK,
    defaultWeight = ClockWeight.BLACK,
    defaultShowDate = false,
    isAnalog = true,
  ),
  PIXEL_SLIM(
    label = "Fine",
    shortLabel = "Fine",
    subtitle = "Trait fin sur 2 lignes",
    defaultFont = ClockFont.OSWALD,
    defaultWeight = ClockWeight.LIGHT,
    defaultShowDate = true,
  ),
  PIXEL_INLINE(
    label = "Compacte",
    shortLabel = "Compacte",
    subtitle = "Sur une ligne avec date",
    defaultFont = ClockFont.INTER,
    defaultWeight = ClockWeight.BOLD,
    defaultShowDate = true,
    defaultOrientation = ClockOrientation.HORIZONTAL,
  ),
  ONEPLUS(
    label = "OnePlus",
    shortLabel = "OnePlus",
    subtitle = "Chiffre « 1 » signature accentué",
    defaultFont = ClockFont.OUTFIT,
    defaultWeight = ClockWeight.BOLD,
    defaultShowDate = true,
    defaultOrientation = ClockOrientation.HORIZONTAL,
  ),
  LINED(
    label = "Lined",
    shortLabel = "Lined",
    subtitle = "Contours géométriques épurés",
    defaultFont = ClockFont.SPACE_GROTESK,
    defaultWeight = ClockWeight.BOLD,
    defaultShowDate = true,
    defaultOrientation = ClockOrientation.HORIZONTAL,
  ),
  COLOR_OS(
    label = "ColorOS",
    shortLabel = "ColorOS",
    subtitle = "Barre d'accent et duo tonal",
    defaultFont = ClockFont.PLUS_JAKARTA,
    defaultWeight = ClockWeight.BOLD,
    defaultShowDate = true,
    defaultOrientation = ClockOrientation.HORIZONTAL,
  ),
  HYPER_OS(
    label = "HyperOS",
    shortLabel = "HyperOS",
    subtitle = "Grands chiffres et pilule météo",
    defaultFont = ClockFont.OSWALD,
    defaultWeight = ClockWeight.BLACK,
    defaultShowDate = true,
    defaultOrientation = ClockOrientation.VERTICAL,
  ),
  DUO_WEATHER(
    label = "Duo Météo",
    shortLabel = "Duo Météo",
    subtitle = "Heures empilées & météo latérale",
    defaultFont = ClockFont.OUTFIT,
    defaultWeight = ClockWeight.BLACK,
    defaultShowDate = true,
    defaultOrientation = ClockOrientation.HORIZONTAL,
    hasBuiltInWeather = true,
  ),
  METEO_SIDE_CAPSULE(
    label = "Météo Latérale",
    shortLabel = "Latérale",
    subtitle = "Horloge large & météo sur le côté",
    defaultFont = ClockFont.PLUS_JAKARTA,
    defaultWeight = ClockWeight.BOLD,
    defaultShowDate = true,
    defaultOrientation = ClockOrientation.HORIZONTAL,
    hasBuiltInWeather = true,
  ),
  ATMOS_SPLIT(
    label = "Atmos Split",
    shortLabel = "Atmos",
    subtitle = "Cadran adaptatif et météo latérale",
    defaultFont = ClockFont.SPACE_GROTESK,
    defaultWeight = ClockWeight.BOLD,
    defaultShowDate = true,
    defaultOrientation = ClockOrientation.HORIZONTAL,
    hasBuiltInWeather = true,
  ),
  LUCIDE_HORIZON(
    label = "Lucide Horizon",
    shortLabel = "Horizon",
    subtitle = "Grande icône Lucide animée & heure en ligne",
    defaultFont = ClockFont.OUTFIT,
    defaultWeight = ClockWeight.BOLD,
    defaultShowDate = true,
    defaultOrientation = ClockOrientation.HORIZONTAL,
    hasBuiltInWeather = true,
  ),
  LUCIDE_STACK(
    label = "Lucide Duo",
    shortLabel = "Lucide Duo",
    subtitle = "Heures empilées & grande icône Lucide animée",
    defaultFont = ClockFont.PLUS_JAKARTA,
    defaultWeight = ClockWeight.BLACK,
    defaultShowDate = true,
    defaultOrientation = ClockOrientation.HORIZONTAL,
    hasBuiltInWeather = true,
  ),
  LUCIDE_EDITORIAL(
    label = "Lucide Éditorial",
    shortLabel = "Éditorial",
    subtitle = "Typo fine, icône Lucide animée & température",
    defaultFont = ClockFont.SPACE_GROTESK,
    defaultWeight = ClockWeight.REGULAR,
    defaultShowDate = true,
    defaultOrientation = ClockOrientation.HORIZONTAL,
    hasBuiltInWeather = true,
  ),
  LUCIDE_HERO(
    label = "Lucide Météo+",
    shortLabel = "Météo+",
    subtitle = "Icône Lucide géante animée & horloge latérale",
    defaultFont = ClockFont.INTER,
    defaultWeight = ClockWeight.BOLD,
    defaultShowDate = true,
    defaultOrientation = ClockOrientation.HORIZONTAL,
    hasBuiltInWeather = true,
  ),
}

@Serializable
enum class ClockWeight(val label: String, val wghtAxis: Int) {
  LIGHT("Fine", 300),
  REGULAR("Normale", 500),
  BOLD("Grasse", 700),
  BLACK("Extra-grasse", 900);

  companion object {
    fun fromAxis(axis: Int): ClockWeight = when {
      axis < 400 -> LIGHT
      axis < 600 -> REGULAR
      axis < 800 -> BOLD
      else -> BLACK
    }

    fun labelForAxis(axis: Int): String = when {
      axis < 250 -> "Ultra-fine"
      axis < 400 -> "Fine"
      axis < 550 -> "Normale"
      axis < 650 -> "Moyenne"
      axis < 780 -> "Grasse"
      else -> "Extra-grasse"
    }
  }
}

@Serializable
enum class ClockPalette(
  val label: String,
  val previewPrimaryHex: Long,
  val previewAccentHex: Long,
) {
  PURE_WHITE("Monochrome", 0xFFFFFFFF, 0xFFC5D0E0),
  DYNAMIC_PIXEL("Couleurs du système", 0xFFD3E3FD, 0xFF7CACF8),
  AZURE_PIXEL("Azur", 0xFFC2E7FF, 0xFF7FCFFF),
  SAGE_MIST("Sauge", 0xFFC4EED0, 0xFF6DD58C),
  TERRACOTTA("Terre cuite", 0xFFFFDBCE, 0xFFFFB59A),
  LAVENDER_IRIS("Lavande", 0xFFEADDFF, 0xFFD0BCFF),
  SOLAR_GOLD("Or solaire", 0xFFFFE082, 0xFFFFCA28),
  OBSIDIAN("Noir profond", 0xFF181C22, 0xFF444B57),
  CUSTOM("Personnalisée", 0xFF7A7298, 0xFFB8B0D4);

  val previewPrimary: Color get() = Color(previewPrimaryHex)
  val previewAccent: Color get() = Color(previewAccentHex)
}

@Serializable
data class ClockWidgetConfig(
  val id: String = "lock_pixel_numeral",
  val name: String = "Numeral",
  val style: ClockStyle = ClockStyle.PIXEL_NUMERAL,
  val font: ClockFont = ClockFont.ARCHIVO_BLACK,
  val dateFont: ClockFont? = null,
  val palette: ClockPalette = ClockPalette.DYNAMIC_PIXEL,
  val monetGroup: MonetColorGroup = MonetColorGroup.TONAL_SPOT,
  val weight: ClockWeight = ClockWeight.BLACK,
  val fontWeightAxis: Int? = null,
  val dateFontWeightAxis: Int? = null,
  val use24Hour: Boolean = true,
  val showDate: Boolean = false,
  val showSeconds: Boolean = false,
  val dropShadow: Boolean = true,
  val shadowIntensity: Float = 0.55f,
  val sizeScale: Float = 1.0f,
  val dateScale: Float = 1.0f,
  val dateGapScale: Float = 1.0f,
  val clockOpacity: Float = 1.0f,
  val digitSpacing: Float = 1.0f,
  val dateFormat: ClockDateFormat = ClockDateFormat.MEDIUM,
  val backgroundStyle: ClockBackgroundStyle = ClockBackgroundStyle.NONE,
  val backgroundOpacity: Float = 0.25f,
  val alignment: ClockAlignment = ClockAlignment.CENTER,
  val colonStyle: ClockColonStyle = ClockColonStyle.COLON,
  val tapAction: WidgetTapAction = WidgetTapAction.SYSTEM_CLOCK,
  val customColorHex: Long = 0xFF7A7298,
  val useDarkTheme: Boolean = true,
  val orientation: ClockOrientation = ClockOrientation.VERTICAL,
  val cityLabel: String = "21°",
  val showWeather: Boolean = false,
  val weatherUnit: WeatherUnit = WeatherUnit.CELSIUS,
  val showWeatherCity: Boolean = false,
  val weatherIconShadow: Boolean = false,
  val highContrastLightBackdrop: Boolean = false,
) {
  val effectiveDateFont: ClockFont get() = dateFont ?: font
  val effectiveWeightAxis: Int get() = (fontWeightAxis ?: weight.wghtAxis).coerceIn(100, 900)
  val effectiveDateWeightAxis: Int get() = (dateFontWeightAxis ?: 500).coerceIn(100, 900)
  val hasEffectiveWeather: Boolean get() = showWeather || style.hasBuiltInWeather

  fun sanitized(): ClockWidgetConfig {
    fun safeFloat(value: Float, min: Float, max: Float, fallback: Float): Float {
      return if (value.isFinite()) value.coerceIn(min, max) else fallback
    }
    return copy(
      id = id.take(64).ifBlank { "default" },
      name = name.take(64).ifBlank { style.label },
      sizeScale = safeFloat(sizeScale, 0.6f, 1.8f, 1.0f),
      dateScale = safeFloat(dateScale, 0.55f, 1.6f, 1.0f),
      dateGapScale = safeFloat(dateGapScale, 0.0f, 1.5f, 0.25f),
      digitSpacing = safeFloat(digitSpacing, 0.8f, 1.3f, 1.0f),
      clockOpacity = safeFloat(clockOpacity, 0.15f, 1.0f, 1.0f),
      backgroundOpacity = safeFloat(backgroundOpacity, 0.0f, 1.0f, 0.25f),
      shadowIntensity = safeFloat(shadowIntensity, 0.1f, 1.0f, 0.55f),
      fontWeightAxis = fontWeightAxis?.coerceIn(100, 900),
      dateFontWeightAxis = dateFontWeightAxis?.coerceIn(100, 900),
      cityLabel = cityLabel.take(40),
    )
  }
}

object DefaultClockPresets {
  val presets: List<ClockWidgetConfig> = ClockStyle.entries.map { style ->
    ClockWidgetConfig(
      id = "preset_${style.name.lowercase()}",
      name = style.label,
      style = style,
      font = style.defaultFont,
      palette = ClockPalette.DYNAMIC_PIXEL,
      monetGroup = MonetColorGroup.TONAL_SPOT,
      weight = style.defaultWeight,
      showDate = style.defaultShowDate,
      showSeconds = false,
      dropShadow = true,
      sizeScale = 1.0f,
      cityLabel = "21°",
      showWeather = style.hasBuiltInWeather,
    )
  }
}

data class CuratedPresetEntry(
  val title: String,
  val subtitle: String,
  val config: ClockWidgetConfig,
)

object CuratedClockPresets {
  val items: List<CuratedPresetEntry> = listOf(
    CuratedPresetEntry(
      title = "Pixel Minimal",
      subtitle = "Compact • Outfit • Météo intégrée",
      config = ClockWidgetConfig(
        id = "curated_pixel_minimal",
        name = "Pixel Minimal",
        style = ClockStyle.PIXEL_INLINE,
        orientation = ClockOrientation.HORIZONTAL,
        font = ClockFont.OUTFIT,
        dateFont = ClockFont.QUICKSAND,
        palette = ClockPalette.DYNAMIC_PIXEL,
        monetGroup = MonetColorGroup.TONAL_SPOT,
        weight = ClockWeight.BOLD,
        sizeScale = 1.45f,
        dateScale = 0.72f,
        dateGapScale = 0.22f,
        showDate = true,
        showWeather = true,
        showWeatherCity = true,
        dropShadow = false,
      ),
    ),
    CuratedPresetEntry(
      title = "Material Éditorial",
      subtitle = "Classique • Chivo • Expressif",
      config = ClockWidgetConfig(
        id = "curated_editorial",
        name = "Material Éditorial",
        style = ClockStyle.PIXEL_CLASSIC,
        orientation = ClockOrientation.VERTICAL,
        font = ClockFont.CHIVO,
        dateFont = ClockFont.SPACE_GROTESK,
        palette = ClockPalette.DYNAMIC_PIXEL,
        monetGroup = MonetColorGroup.EXPRESSIVE,
        weight = ClockWeight.BOLD,
        sizeScale = 1.25f,
        dateScale = 0.90f,
        dateGapScale = 0.45f,
        showDate = true,
        showWeather = false,
        dropShadow = true,
      ),
    ),
    CuratedPresetEntry(
      title = "Météo Matinale",
      subtitle = "Météo Pixel • Plus Jakarta • Vibrant",
      config = ClockWidgetConfig(
        id = "curated_morning_weather",
        name = "Météo Matinale",
        style = ClockStyle.PIXEL_WEATHER,
        orientation = ClockOrientation.HORIZONTAL,
        font = ClockFont.PLUS_JAKARTA,
        dateFont = ClockFont.INTER,
        palette = ClockPalette.DYNAMIC_PIXEL,
        monetGroup = MonetColorGroup.VIBRANT,
        weight = ClockWeight.BOLD,
        sizeScale = 1.15f,
        dateScale = 0.95f,
        showDate = true,
        showWeather = true,
        showWeatherCity = true,
      ),
    ),
    CuratedPresetEntry(
      title = "Bulle Expressive",
      subtitle = "Bulle • Bagel Fat One • Bicolore",
      config = ClockWidgetConfig(
        id = "curated_bubble_expressive",
        name = "Bulle Expressive",
        style = ClockStyle.PIXEL_INFLATE,
        orientation = ClockOrientation.VERTICAL,
        font = ClockFont.BAGEL_FAT_ONE,
        dateFont = ClockFont.FREDOKA,
        palette = ClockPalette.DYNAMIC_PIXEL,
        monetGroup = MonetColorGroup.FRUIT_SALAD,
        weight = ClockWeight.BLACK,
        sizeScale = 1.30f,
        dateScale = 0.95f,
        showDate = true,
        showWeather = true,
        dropShadow = true,
      ),
    ),
    CuratedPresetEntry(
      title = "Analogique Classique",
      subtitle = "Cadran Pixel • Aiguilles • Météo",
      config = ClockWidgetConfig(
        id = "curated_analog_classic",
        name = "Analogique Classique",
        style = ClockStyle.PIXEL_ANALOG_BOLD,
        font = ClockFont.INTER,
        dateFont = ClockFont.OUTFIT,
        palette = ClockPalette.DYNAMIC_PIXEL,
        monetGroup = MonetColorGroup.TONAL_SPOT,
        weight = ClockWeight.BOLD,
        sizeScale = 1.05f,
        showDate = true,
        showWeather = true,
      ),
    ),
    CuratedPresetEntry(
      title = "Néon Rétro",
      subtitle = "Métro • Orbitron • Contraste fort",
      config = ClockWidgetConfig(
        id = "curated_neon_retro",
        name = "Néon Rétro",
        style = ClockStyle.PIXEL_METRO,
        orientation = ClockOrientation.VERTICAL,
        font = ClockFont.ORBITRON,
        dateFont = ClockFont.CHAKRA_PETCH,
        palette = ClockPalette.DYNAMIC_PIXEL,
        monetGroup = MonetColorGroup.HIGH_CONTRAST,
        weight = ClockWeight.BOLD,
        sizeScale = 1.15f,
        showDate = true,
        showWeather = true,
      ),
    ),
    CuratedPresetEntry(
      title = "Finesse Aérienne",
      subtitle = "Fine • Space Grotesk • Pastel doux",
      config = ClockWidgetConfig(
        id = "curated_airy_thin",
        name = "Finesse Aérienne",
        style = ClockStyle.PIXEL_SLIM,
        orientation = ClockOrientation.VERTICAL,
        font = ClockFont.SPACE_GROTESK,
        dateFont = ClockFont.DM_SANS,
        palette = ClockPalette.DYNAMIC_PIXEL,
        monetGroup = MonetColorGroup.SPRITZ,
        weight = ClockWeight.LIGHT,
        sizeScale = 1.30f,
        showDate = true,
        showWeather = false,
      ),
    ),
    CuratedPresetEntry(
      title = "Grand Format Pixel",
      subtitle = "Numéral • Rubik • Fidèle au fond",
      config = ClockWidgetConfig(
        id = "curated_bold_numeral",
        name = "Grand Format Pixel",
        style = ClockStyle.PIXEL_NUMERAL,
        orientation = ClockOrientation.VERTICAL,
        font = ClockFont.RUBIK,
        dateFont = ClockFont.OUTFIT,
        palette = ClockPalette.DYNAMIC_PIXEL,
        monetGroup = MonetColorGroup.CONTENT,
        weight = ClockWeight.BLACK,
        sizeScale = 1.45f,
        showDate = true,
        showWeather = true,
        dropShadow = true,
      ),
    ),
  )
}
