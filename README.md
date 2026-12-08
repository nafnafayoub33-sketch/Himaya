# Hmaya — App Android dyal contrôle parental

Hmaya katbloki les sites porno w ay contenu fih la3ra 3la telephone dyal drari, f ga3 les applications w les navigateurs, w katmna3 ldrari ytfiwha wla ymss7oha. L-walid kayt7kem fiha b code PIN.

> Kotlin natif · Jetpack Compose · Clean architecture · Min Android 8.0 (API 26)

---

## 1. Chno katdir

| Couche | Kifach khdama |
|---|---|
| **Filtre DNS** (`vpn/`) | VPN local "DNS-only": walou ma kaykhrej mn telephone mn ghir DNS. Kol domaine kayt-checka: lista locale + kalimat → `NXDOMAIN` (mbloqué). Lba9i kaymchi l **CleanBrowsing Family** (wla **AdGuard Family**) li kaybloki des millions dyal sites adultes, proxys w VPN, w kayfrad **SafeSearch** 3la Google, Bing w YouTube. |
| **Anti-contournement DNS** | Les DNS publics (8.8.8.8, 1.1.1.1, 9.9.9.9…) kaydouzo hta homa mn l-filtre: DNS normal kayjaweb 3lih Hmaya, w DNS-over-HTTPS/TLS kaytbloka. Les domaines DoH (dns.google, cloudflare-dns.com…) mbloquyin, w Firefox kaytfa 3lih DoH automatiquement. |
| **Guard** (`guard/`) | Service d'accessibilité: kaychouf l'adresse f Chrome, Samsung Internet, Firefox, Brave, Edge, Opera, DuckDuckGo…, w ay texte tktb (recherche f ay app). Ila l9a kelma mamnou3a → kayrja3 w kayban écran "Contenu bloqué". Kaysedd les apps li bloquiti. |
| **Anti-tamper** | Kaysedd ay écran f Settings fih "Hmaya" (infos sur l'app, désinstaller, accessibilité, admin, liste VPN), les dialogues VPN (bach ma ydkhlouch VPN akhor), w l-dialogue "DNS privé". Watchdog kay3awd ychghal l-filtre ila t7bes. |
| **Anti-uninstall** (`admin/`) | Administrateur de l'appareil bla ta policy: Android ma kaykhallich tmss7 l'app. |
| **PIN parent** (`core/security/`) | PBKDF2-SHA256 (120 000 itérations + salt), blocage progressif mor 5 ghaltat (1, 2, 4… min, max 1h). |
| **Mode maintenance** | L-walid kayft7 les réglages dyal telephone 15 min (l-filtre DNS kaybqa khddam). Les boutons dyal configuration kayft7oh automatiquement. |

Privacy: walou ma kayt-sauvegarda wla kaytsift. L-7aja lwa7ida li katkhrej hiya les requêtes DNS l service familial li khtariti.

---

## 2. Structure dyal projet

```
app/src/main/java/com/hmaya/guard/
├── core/                 ← Kotlin pur (bla Android), testé
│   ├── filter/           FilterPolicy, DomainMatcher, KeywordMatcher, TextNormalizer,
│   │                     TamperRules, BrowserCatalog
│   ├── dns/              DnsMessage, Ipv4UdpPacket, DnsProvider, BypassResolvers
│   └── security/         PinHasher, LockoutPolicy, MaintenanceWindow
├── data/                 SettingsRepository (DataStore), BlocklistRepository, InstalledAppsRepository
├── vpn/                  FilterVpnService, DnsProxy, UpstreamResolver
├── guard/                GuardAccessibilityService, BlockedActivity
├── admin/                GuardDeviceAdminReceiver
├── system/               ProtectionController, ProtectionStatus, BootReceiver, Notifications
├── ui/                   MainActivity, MainViewModel, HmayaRoot, screens/, components/, theme/
├── AppContainer.kt       Injection manuelle (bla Hilt, bach nb9aw simples)
└── HmayaApp.kt
app/src/main/assets/blocklist/
├── domains.txt           Sites mbloquyin dima (+ TLD kamlin: .xxx, .porn, .sex…)
└── keywords.txt          Kalimat (anglais, français, arabe)
app/src/test/             34 tests unitaires (filtre, DNS, PIN…)
```

Règle dyal dépendances: `ui` → `data`/`system` → `core`. `core` ma kay3ref walou 3la Android.

---

## 3. Build

1. Ft7 l-dossier `Hmaya` f **Android Studio** (version jdida).
2. Khalli Gradle ysynchroniser (ghaykhlli SDK 37 ila ma kanch).
3. **Run ▶** 3la telephone, wla: `./gradlew assembleDebug`
4. Tests: `./gradlew test`

Versions (f `gradle/libs.versions.toml`): AGP 9.5.0, Gradle 9.6.0, Kotlin 2.4.21, Compose BOM 2026.12.00.
Ila sync ma daztch 3la chi version, beddelha f `libs.versions.toml` wla st3ml *AGP Upgrade Assistant*.

APK release: `Build → Generate Signed App Bundle / APK…`.

### APK release b GitHub Actions

- Kol push kaybni `Hmaya-release-unsigned.apk` (bla signature) w kay7ttou m3a `apksigner.jar` f un *draft release* (ghir nta li katchoufo).
- Siyni b l-clé dyalk (`hmaya-release.jks`), dima b nefs l-clé, sinon ma t9derch tdir mise à jour bla ma tmss7 l-app:
  ```
  java -jar apksigner.jar sign --ks hmaya-release.jks --ks-key-alias hmaya \
       --v1-signing-enabled true --out Hmaya.apk Hmaya-release-unsigned.apk
  ```
- Wla b Gradle f PC: `HMAYA_KEYSTORE`, `HMAYA_KEYSTORE_PASSWORD`, `HMAYA_KEY_ALIAS`, `HMAYA_KEY_PASSWORD` → `./gradlew assembleRelease`.
- ⚠️ Ma t7ettch `hmaya-release.jks` f l-repo (public). 7ddih f blasa amena: ila tdi3, ma ghatb9ach t9der tdir mises à jour.
- Zid `versionCode` f `app/build.gradle.kts` f kol version jdida.

### Installation (Play Protect)

Android kaybloki les APK li kaytleb Accessibilité ila jaw men barra Play Store ("App not installed").
Tfi *Play Store → Play Protect → ⚙ → Scan apps with Play Protect*, installi, w rj3 sh3lo.

---

## 4. Configuration 3la telephone dyal drari

1. Installi l'app w 7ellha → **dir code PIN** (6 ar9am a7san).
2. Kat-t7el liste dyal "Protection". Les réglages kaykounou ma7loulin 20 min bach tkemmel. Dir kol étape:
   - **Filtre des sites** → Activer → 9bel demande VPN.
   - **VPN permanent** → Réglages VPN → ⚙ 7da Hmaya → **VPN permanent: ON**.
     ⚠️ **"Bloquer les connexions sans VPN" khassha tb9a OFF** (sinon Internet ghaytqte3, 7it VPN kaydouz ghir DNS).
   - **Surveillance de l'écran** → Accessibilité → Hmaya → ON.
     Android 13+: ila kan grisé → *Infos sur l'appli → ⋮ → Autoriser les paramètres restreints*.
   - **Protection contre la désinstallation** → Activer l'administrateur.
   - **Fonctionnement en arrière-plan** → Autoriser.
3. Mlli kolchi ✓ → **Verrouiller**. Daba ila dar lwld chi 7aja, ghaychouf ghir l'écran dyal PIN.

Test sghir: ft7 Chrome w kteb `pornhub.com` wla `sex` f Google → khass ytbloka.

---

## 5. Zid sites wla kalimat

- **Mn l'app** (Espace parent → Listes): sites bloqués, sites autorisés (ex. site dyal mdrasa li ytbloka bl ghalat), mots interdits, applications bloquées.
- **Mn l-code**: `assets/blocklist/domains.txt` w `keywords.txt`.
  - Kelma ≤ 3 7rouf → kelma kamla bou7dha (`sex` kaybloki "sex videos" machi "sussex").
  - Kelma twila → f ay blasa (`porn` f "pornhub.com").
  - `=kelma` → forcer kelma kamla. `~kelma` → forcer f ay blasa.
  - L-3arbiya kat-normalisa (أ إ آ → ا، ة → ه، ى → ي، tachkil), w "p0rn" → "porn".

---

## 6. Limites (khassek t3rafhom)

- **Mode sans échec / factory reset**: ta app ma t9der tmn3hom (ghir appareil géré b MDM). Zid **Google Family Link** bach tt7kem f l'installation dyal apps.
- **Tsawer dakhel apps msmou7in** (Instagram, Telegram, X, Snapchat…): Hmaya ma kat-analyser tsawer. Ila bghiti, bloqui had les apps f "Applications bloquées" wla st3ml les réglages dyalhom.
- **Navigateurs ma m3roufinch**: l-filtre DNS khddam, walakin check dyal l'adresse la. Opera Mini (mode économie) kaydouz mn serveurs dyal Opera → ila bghiti bloquih.
- **Ids dyal URL bar** f les navigateurs ymken ytbdlou m3a les mises à jour (`core/filter/BrowserCatalog.kt`).
- **Tbdil dyal sa3a** y9der y9sser blocage dyal PIN → st3ml PIN dyal 6 ar9am.

---

## 7. Google Play (ila bghiti tpubliha)

- Accessibilité: Play katlb déclaration + "prominent disclosure" (description dyal service deja katchr7 chno kaydir).
- VpnService: contrôle parental use case m9boul, walakin khass déclaration.
- Khass *politique de confidentialité*.
Ana machi avocat: 9ra les règles dyal Play 9bel ma tpublier.
