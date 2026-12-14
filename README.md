# fpixel-proxy

Multi-architecture **Velocity + Geyser + Floodgate + `fpixel-bridge-plugin`** proxy repository voor **FPixel v3** (Sprint 2: Card 2.1 & Card 2.2), compatibel met `linux/arm64` (M4 dev) en `linux/amd64` (16 GB VPS).

## Onderdelen

- **Velocity 3.4** (`config/velocity/velocity.toml.template`): moderne player-info forwarding vóór Paper 26.3 v2 en een verplichte `quarantine`-server voor ongeauthenticeerde sessies.
- **Geyser-Velocity + Floodgate-Velocity** (`config/geyser/config.yml`, `config/floodgate/config.yml`):
  - Bedrock UDP `19132`, `auth-type: floodgate`
  - `username-prefix: ""` (stript `.`-prefix)
  - `player-link.enable-global-linking: true`
- **`fpixel-bridge-plugin`** (`fpixel-bridge-plugin/`, Java 21 + Gradle):
  - Verbindt met `fpixel-platform-core` (`POST /auth/register`, `POST /auth/login`, `POST /internal/v2/claim` met `X-Internal-Api-Key`).
  - **Lobby-quarantaine**: blokkeert chat, server-transfers en alle commando's behalve `/register` en `/login` vóór authenticatie (voorkomt account-kaping via v2 `online-mode: false`).
  - **Canonieke weergave**: toont ingelogde spelers in chat en tablist onder hun centrale `fpixel_accounts.username`, zonder `[Java]`/`[Bedrock]` of `.`-prefix.

## Koppeling met bestaande Paper 26.3 v2-server

1. **Verwijder `Geyser-Spigot` van Paper 26.3** (Geyser draait nu op de Velocity-proxy) en houd **`floodgate-spigot`** op Paper voor Floodgate-key-verificatie en Bedrock-skins/forms.
2. **Modern forwarding op Paper** (`config/paper-global.yml`):
   ```yaml
   proxies:
     velocity:
       enabled: true
       online-mode: false
       secret: "<zelfde waarde als VELOCITY_FORWARDING_SECRET>"
   ```
   Zet daarnaast `online-mode=false` in `server.properties` (en bescherm de Paper-poort `25566` met firewall/loopback zodat alleen Velocity kan verbinden).
3. **Floodgate `key.pem` delen**:
   Kopieer de gegenereerde Floodgate-sleutel uit het proxy-volume (`/server/data/floodgate-key.pem`) naar `plugins/floodgate/key.pem` op de Paper 26.3 v2-server (en stel op Paper eveneens `username-prefix: ""` in).

## In-game Commando's

| Commando | Beschikbaar in quarantaine | Beschrijving |
| :--- | :--- | :--- |
| `/register <email> <wachtwoord>` | Ja | Maakt een nieuw FPixel v3 account aan (`POST /auth/register`) en verlaat quarantaine. |
| `/login <wachtwoord>` | Ja | Logt in met bestaande FPixel v3 credentials (`POST /auth/login`) en verlaat quarantaine. |
| `/claim` | Nee (pas na `/login` of `/register`) | Koppelt het huidige Java- of Bedrock/Floodgate-profiel aan `fpixel_uuid` (`POST /internal/v2/claim`). |

## Java 21 Plugin Bouwen & Testen

```bash
cd fpixel-bridge-plugin
./gradlew clean test jar --no-daemon
```

De gecompileerde plugin staat daarna in `fpixel-bridge-plugin/build/libs/fpixel-bridge-plugin-0.1.0.jar`.
