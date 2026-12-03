<div align="center">
  <img src="Logo.png" alt="Pixel Widget Logo" width="128" height="128" />
  <h1>Pixel Widget</h1>
  <p>
    <strong>Widgets d'horloge Material Expressive pour Android</strong><br />
    Synchronisés en direct avec votre fond d'écran système, le moteur Monet et la météo animée à 120 Hz.
  </p>

  <p>
    <a href="https://github.com/AndreKoutomi/Pixel-Widget/releases/latest">
      <img src="https://img.shields.io/github/v/release/AndreKoutomi/Pixel-Widget?style=for-the-badge&color=0078FF&label=Release" alt="Latest Release" />
    </a>
    <a href="LICENSE">
      <img src="https://img.shields.io/badge/License-MIT-34A853?style=for-the-badge" alt="License: MIT" />
    </a>
    <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0+" />
    <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin & Jetpack Compose" />
  </p>
</div>

---

## ✨ Fonctionnalités principales

- **Design Material 3 Expressive (Android 17)** : interface claire, cartes segmentées, icônes vectorielles [Tabler Icons](https://icones.js.org/collection/tabler) et typographie dynamique.
- **Moteur Monet adaptatif en direct** : lit les tonalités système issues de votre fond d'écran actif et propose des groupes adaptatifs (*Équilibré*, *Expressif*, *Vibrant*, *Bicolore*, *Pastel doux*, *Fidèle au fond*).
- **Prévisualisation temps réel sur votre vrai fond d'écran** : simulation fidèle de l'écran d'accueil avec défilement fluide et flou progressif.
- **66+ polices & contrôle indépendant** : personnalisation séparée de la police de l'heure et de la date, de la graisse (*Fine*, *Normale*, *Grasse*, *Extra-grasse*), de la taille, de l'espacement et de l'écart date/heure.
- **Météo en direct & animations 120 Hz** : données temps réel via [Open-Meteo](https://open-meteo.com/) (recherche de ville ou localisation) avec icônes météo animées Google Pixel natives sur le widget (`AnimatedVectorDrawable` sur `RenderThread`).
- **Icône adaptative & Monochrome Material Expressive** : prise en charge complète du thème d'icônes Android (`<monochrome>`).
- **Mises à jour intégrées (GitHub Releases)** : menu dédié **Mises à jour** pour vérifier, télécharger et installer les nouvelles versions directement dans l'application.

---

## 📸 Captures d'écran

<div align="center">
  <table>
    <tr>
      <td align="center"><strong>Widget sur l'écran d'accueil</strong></td>
      <td align="center"><strong>Écran principal</strong></td>
      <td align="center"><strong>Styles d'horloge</strong></td>
    </tr>
    <tr>
      <td><img src="docs/screenshots/00_homescreen_widget.jpg" alt="Widget Pixel Widget sur l'écran d'accueil" width="250" /></td>
      <td><img src="docs/screenshots/01_hub.png" alt="Écran principal Pixel Widget" width="250" /></td>
      <td><img src="docs/screenshots/01b_styles.png" alt="Styles d'horloge Pixel Widget" width="250" /></td>
    </tr>
    <tr>
      <td align="center"><strong>Polices & graisses</strong></td>
      <td align="center"><strong>Moteur Monet</strong></td>
      <td align="center"><strong>Disposition & taille</strong></td>
    </tr>
    <tr>
      <td><img src="docs/screenshots/02_fonts.png" alt="Sélection de polices" width="250" /></td>
      <td><img src="docs/screenshots/03_colors.png" alt="Couleurs Monet adaptatives" width="250" /></td>
      <td><img src="docs/screenshots/04_layout.png" alt="Disposition et taille" width="250" /></td>
    </tr>
    <tr>
      <td align="center"><strong>Mises à jour GitHub</strong></td>
      <td align="center"><strong>À propos & mentions</strong></td>
      <td align="center"></td>
    </tr>
    <tr>
      <td><img src="docs/screenshots/05_updates.png" alt="Mises à jour in-app" width="250" /></td>
      <td><img src="docs/screenshots/06_about.png" alt="À propos et développeur" width="250" /></td>
      <td></td>
    </tr>
  </table>
</div>

---

## 📲 Installation

1. Téléchargez le dernier APK depuis la page [**Releases**](https://github.com/AndreKoutomi/Pixel-Widget/releases/latest).
2. Installez `Pixel-Widget-v1.0.apk` sur votre appareil Android (Android 8.0 / API 26 ou supérieur recommandé).
3. Faites un appui long sur votre écran d'accueil → **Widgets** → **Pixel Widget** (ou utilisez le bouton **`+`** en haut à droite de l'application).
4. Pour recevoir les prochaines versions directement dans l'app, ouvrez **Mises à jour** → **Vérifier les mises à jour**.

---

## 🛠️ Stack technique

- **Langage & UI** : Kotlin, Jetpack Compose, Material 3 Expressive
- **Widgets** : `AppWidgetProvider`, `RemoteViews`, rendu Canvas haute densité & `AnimatedVectorDrawable`
- **Météo** : Open-Meteo Forecast & Geocoding API
- **Mises à jour** : GitHub Releases REST API + `FileProvider`
- **Icônes** : Tabler Icons (MIT)

---

## 👤 Développeur & Contact

- **Nom** : André Koutomi
- **Email** : [andre.koutomi98@gmail.com](mailto:andre.koutomi98@gmail.com)
- **GitHub** : [@AndreKoutomi](https://github.com/AndreKoutomi)

---

## 📄 Licence

Ce projet est distribué sous licence **MIT** — voir le fichier [LICENSE](LICENSE) pour plus de détails.
