# Guide de Déploiement Complet — AtelierPro (`api-atelierpro.crfdmali.org`)

Ce guide réunit **tous les livrables**, les **commandes exactes** (y compris la génération du `.aab`), les **clés à générer** et l’emplacement exact des fichiers sur votre serveur Cloud Apache :

| Composant | Emplacement dans le projet | URL de production recommandée |
| :--- | :--- | :--- |
| **API REST SaaS** | `backend-php/{config,src,public,database,scripts}` | `https://api-atelierpro.crfdmali.org/api/...` |
| **Page éditeur (licences & suivi)** | `backend-php/admin/` | `https://api-atelierpro.crfdmali.org/admin/` |
| **Vitrine de l'application** | `site-vitrine/index.html` | `https://atelierpro.crfdmali.org/` *(ou `https://api-atelierpro.crfdmali.org/`)* |
| **Politique de confidentialité (Google Play)** | `site-vitrine/privacy.html` | `https://atelierpro.crfdmali.org/privacy.html` |
| **Application Android (`.aab`)** | `android/` | Google Play Console (`com.atelierpro.couture`) |

---

## 1. Prérequis

### Sur votre hébergement Cloud (Apache / cPanel / mutualisé ou VPS)
- **Sous-domaine API & Admin** : `api-atelierpro.crfdmali.org` → `/home/<votre_compte>/public_html/api-atelierpro`
- **Sous-domaine Vitrine & Confidentialité** (recommandé) : `atelierpro.crfdmali.org` → `/home/<votre_compte>/public_html/atelierpro`
- **SSL/HTTPS actif** (Let's Encrypt / AutoSSL cPanel) sur les deux sous-domaines
- **PHP ≥ 8.1** avec les extensions : `pdo_mysql`, `json`, `mbstring`, `fileinfo`, `openssl`
- **Paramètres PHP recommandés** (*MultiPHP INI Editor* ou `php.ini`) :
  ```ini
  upload_max_filesize = 8M
  post_max_size = 16M
  memory_limit = 256M
  max_execution_time = 60
  display_errors = Off
  log_errors = On
  ```
- **Apache** : module `mod_rewrite` activé et `AllowOverride All` (sur VPS).
- **Base de données** : MySQL 8.0+ ou MariaDB 10.4+ (`InnoDB`, `utf8mb4_unicode_ci`).

### Sur votre ordinateur (pour générer le `.aab` et les clés)
- **JDK 17** (`java -version`)
- **Android Studio** + **Android SDK 35**
- **Gradle** *(ou création du wrapper `gradlew`, voir section 7)*
- **OpenSSL** (`openssl version`)

---

## 2. Clés & secrets à générer (et où les mettre)

Ne réutilisez **jamais** les valeurs d'exemple. Conservez une copie chiffrée de toutes ces clés hors serveur.

| Clé / Secret | Commande de génération | Où la placer |
| :--- | :--- | :--- |
| **`DB_PASS`** | `openssl rand -base64 24` | Utilisateur MySQL + `/home/<votre_compte>/secure/.env` (`DB_PASS=...`) |
| **`JWT_SECRET`** | `openssl rand -hex 32` | `/home/<votre_compte>/secure/.env` (`JWT_SECRET=...`) |
| **`LICENSE_SECRET`** | `openssl rand -hex 32` | **Identique à 100 %** dans :<br>1) `/home/<votre_compte>/secure/.env` (`LICENSE_SECRET=...`)<br>2) `android/app/src/main/java/com/atelierpro/couture/license/LicenseManager.kt` (`SECRET_KEY`)<br>3) `src/utils/license.ts` (`LICENSE_SECRET`, seulement si vous hébergez la démo web) |
| **Mot de passe Éditeur / Admin** | ≥ 14 caractères aléatoires | Passé à `scripts/create_admin.php` (stocké haché bcrypt dans la table `admins`) |
| **`release-keystore.jks`** | Voir `keytool` ci-dessous | `android/release-keystore.jks` **(hors Git, indispensable à vie pour les mises à jour Play Store)** |
| **`storePassword` / `keyPassword`** | ≥ 16 caractères aléatoires | `android/keystore.properties` *(copié depuis `android/keystore.properties.example`, hors Git)* |

### Commandes exactes

```bash
# Générer JWT_SECRET (64 caractères hex)
openssl rand -hex 32

# Générer LICENSE_SECRET (64 caractères hex)
openssl rand -hex 32

# Générer DB_PASS
openssl rand -base64 24

# Générer la clé de signature Play Store (une seule fois)
keytool -genkey -v \
  -keystore android/release-keystore.jks \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -alias atelierpro-release
```

---

## 3. Fichiers exacts à charger sur le Cloud

⚠️ Activez **« Afficher les fichiers cachés »** dans FileZilla / cPanel pour ne pas oublier les fichiers `.htaccess`.

### Arborescence cible

```text
/home/<votre_compte>/
├── secure/                                    # HORS public_html (inaccessible via le Web)
│   ├── .env                                   # Secrets DB, JWT_SECRET, LICENSE_SECRET (chmod 600)
│   ├── backups/                               # Sauvegardes MySQL quotidiennes (chmod 700)
│   └── atelierpro-core/                       # backend-php/{config,database,scripts,src}
│       ├── config/
│       ├── database/
│       ├── scripts/
│       └── src/
└── public_html/
    ├── api-atelierpro/                        # https://api-atelierpro.crfdmali.org
    │   ├── .htaccess                          # ⚠️ Obligatoire (routage API + sécurité)
    │   ├── index.php
    │   ├── uploads/
    │   │   └── .htaccess                      # ⚠️ Bloque l'exécution de scripts
    │   └── admin/                             # Page éditeur (licences, appareils, suivi)
    │       ├── index.php
    │       ├── api/check_device.php
    │       ├── config/ (.htaccess + db.php)
    │       ├── includes/ (.htaccess + auth.php + layout.php)
    │       └── pages/ (login.php, dashboard.php, ateliers.php, atelier_details.php, generer_code.php, logout.php)
    └── atelierpro/                            # https://atelierpro.crfdmali.org (Vitrine + Confidentialité)
        ├── index.html                         # Copie de site-vitrine/index.html
        └── privacy.html                       # Copie de site-vitrine/privacy.html
```

### Tableau local → Cloud

| Source locale | Destination serveur |
| :--- | :--- |
| `backend-php/config/` | `/home/<votre_compte>/secure/atelierpro-core/config/` |
| `backend-php/database/` | `/home/<votre_compte>/secure/atelierpro-core/database/` |
| `backend-php/scripts/` | `/home/<votre_compte>/secure/atelierpro-core/scripts/` |
| `backend-php/src/` | `/home/<votre_compte>/secure/atelierpro-core/src/` |
| `backend-php/public/.htaccess` | `/home/<votre_compte>/public_html/api-atelierpro/.htaccess` |
| `backend-php/public/index.php` | `/home/<votre_compte>/public_html/api-atelierpro/index.php` |
| `backend-php/public/uploads/.htaccess` | `/home/<votre_compte>/public_html/api-atelierpro/uploads/.htaccess` |
| `backend-php/admin/` *(avec les `.htaccess`)* | `/home/<votre_compte>/public_html/api-atelierpro/admin/` |
| `site-vitrine/index.html` | `/home/<votre_compte>/public_html/atelierpro/index.html` |
| `site-vitrine/privacy.html` | `/home/<votre_compte>/public_html/atelierpro/privacy.html` |

*(Si vous ne créez pas le sous-domaine `atelierpro.crfdmali.org`, vous pouvez aussi copier `site-vitrine/index.html` et `site-vitrine/privacy.html` directement dans `/home/<votre_compte>/public_html/api-atelierpro/` — Apache les servira automatiquement sur `https://api-atelierpro.crfdmali.org/index.html` et `https://api-atelierpro.crfdmali.org/privacy.html`.)*

### Commandes `rsync` (si vous avez SSH)

```bash
USER_SSH="votre_compte"
HOST="api-atelierpro.crfdmali.org"
REMOTE_HOME="/home/${USER_SSH}"

ssh "${USER_SSH}@${HOST}" "mkdir -p ${REMOTE_HOME}/secure/atelierpro-core ${REMOTE_HOME}/secure/backups ${REMOTE_HOME}/public_html/api-atelierpro/uploads ${REMOTE_HOME}/public_html/atelierpro"

rsync -avz backend-php/config backend-php/database backend-php/scripts backend-php/src \
  "${USER_SSH}@${HOST}:${REMOTE_HOME}/secure/atelierpro-core/"

rsync -avz backend-php/public/.htaccess backend-php/public/index.php \
  "${USER_SSH}@${HOST}:${REMOTE_HOME}/public_html/api-atelierpro/"
rsync -avz backend-php/public/uploads/.htaccess \
  "${USER_SSH}@${HOST}:${REMOTE_HOME}/public_html/api-atelierpro/uploads/"
rsync -avz backend-php/admin/ \
  "${USER_SSH}@${HOST}:${REMOTE_HOME}/public_html/api-atelierpro/admin/"

# Vitrine + Politique de confidentialité Google Play
rsync -avz site-vitrine/index.html site-vitrine/privacy.html \
  "${USER_SSH}@${HOST}:${REMOTE_HOME}/public_html/atelierpro/"
```

---

## 4. Base de données MySQL & fichier `secure/.env`

### 4.1 Import du schéma SQL (13 tables)
Créez la base et l'utilisateur dans cPanel, puis importez `schema.sql` :

```bash
mysql -u crfdmali_atelierpro_usr -p crfdmali_atelierpro \
  < /home/<votre_compte>/secure/atelierpro-core/database/schema.sql
```
*(Via phpMyAdmin sur mutualisé : supprimez les lignes `CREATE DATABASE` et `USE` en haut du fichier avant import.)*

*(Migration si une base existe déjà avec l'ancien schéma :)*
```sql
ALTER TABLE ateliers
  MODIFY COLUMN plan_abonnement ENUM('free', 'pro', 'atelier_plus') NOT NULL DEFAULT 'free',
  MODIFY COLUMN max_appareils TINYINT UNSIGNED NOT NULL DEFAULT 1,
  ADD COLUMN transferts_utilises INT UNSIGNED NOT NULL DEFAULT 0,
  ADD COLUMN max_transferts INT UNSIGNED NOT NULL DEFAULT 2;

ALTER TABLE licences_codes
  MODIFY COLUMN formule ENUM('P1', 'X1', 'TR') NOT NULL;
```

### 4.2 Créer `/home/<votre_compte>/secure/.env`

```dotenv
DB_HOST=127.0.0.1
DB_PORT=3306
DB_NAME=crfdmali_atelierpro
DB_USER=crfdmali_atelierpro_usr
DB_PASS=VOTRE_MOT_DE_PASSE_MYSQL

JWT_SECRET=VOTRE_CLE_JWT_64_HEX
JWT_TTL_SECONDS=2592000

LICENSE_SECRET=VOTRE_CLE_LICENSE_64_HEX

APP_BASE_URL=https://api-atelierpro.crfdmali.org
CORS_ALLOWED_ORIGIN=https://atelierpro.crfdmali.org
TRUSTED_PROXY=false
```
*(Activez `TRUSTED_PROXY=true` uniquement si Cloudflare ou un reverse proxy se trouve devant Apache.)*

### 4.3 Permissions & contrôle de syntaxe PHP

```bash
REMOTE_HOME="/home/<votre_compte>"
chmod 750 "${REMOTE_HOME}/secure" "${REMOTE_HOME}/secure/atelierpro-core"
chmod 700 "${REMOTE_HOME}/secure/backups"
chmod 600 "${REMOTE_HOME}/secure/.env"
chmod 755 "${REMOTE_HOME}/public_html/api-atelierpro/uploads"

find "${REMOTE_HOME}/secure/atelierpro-core" "${REMOTE_HOME}/public_html/api-atelierpro" \
  -name '*.php' -exec php -l {} \;
```

---

## 5. Page Éditeur (créer les licences & suivre l'application)

La page éditeur complète est déjà intégrée dans **`backend-php/admin/`** et sera accessible sur :
**`https://api-atelierpro.crfdmali.org/admin/`**

### 5.1 Créer le compte éditeur (obligatoire, une seule fois en SSH)

```bash
php /home/<votre_compte>/secure/atelierpro-core/scripts/create_admin.php \
  "Admin AtelierPro" \
  "crfd.mali@gmail.com" \
  "VotreMotDePasseAdminTresFort!"
```

### 5.2 Ce que vous pouvez faire depuis la page éditeur
- **Connexion sécurisée** (`pages/login.php`) : session HTTPS + jeton CSRF + limitation de tentatives (5 essais / 15 min).
- **Tableau de bord & suivi** (`pages/dashboard.php`) : total ateliers, ateliers actifs, comptes expirés, revenus du mois en FCFA, et relance WhatsApp en 1 clic des comptes expirant dans ≤ 5 jours.
- **Ateliers, appareils & transferts de licence** (`pages/ateliers.php` et `pages/atelier_details.php`) : recherche, pagination (50/page), création manuelle d'un atelier (plan Gratuit à vie), blocage/autorisation/suppression d'un appareil, modification du quota `max_appareils`, et outil **« Régénérer / Transférer la licence »** (en cas de perte de téléphone : max **2 transferts/an** sur `P1` Pro Offline, **5/an** sur `X1` Full Cloud ; génère un code de remplacement sans prolonger l'échéance, journalise une ligne `TR` et libère les anciens appareils).
- **Générateur de codes & paiements** (`pages/generer_code.php`) : choix de l'atelier, formule annuelle (**Gratuit** = 0 FCFA à vie sans code, **`P1` Pro Offline** = 10 000 FCFA/an · 1 appareil hors-ligne, tout illimité + 2 transferts/an, **`X1` Full Cloud** = 25 000 FCFA/an · jusqu'à 5 appareils + Synchro Cloud + support prioritaire), mode de paiement (`Orange Money`, `Moov Money`, `Espèces`), référence transaction, prolongation automatique + mise à jour des quotas (`max_appareils`, `max_transferts`, réinitialisation de `transferts_utilises` à `0`) et bouton **Envoyer le code sur WhatsApp**.

*(Génération rapide en ligne de commande si besoin — `P1` ou `X1` :)*
```bash
php /home/<votre_compte>/secure/atelierpro-core/scripts/generate_license_code.php ATEL-7K4M P1
```

---

## 6. Vitrine de l'app & Page de confidentialité (Google Play Console)

### 6.1 Vitrine publique (`site-vitrine/index.html`)
- Une fois chargée sur `https://atelierpro.crfdmali.org/` (ou `/api-atelierpro/index.html`), remplacez le lien `href="#tarifs"` du bouton **« Version gratuite (Google Play) »** par votre vraie URL Google Play dès que l'application est publiée.
- Elle inclut déjà les fonctionnalités, les 3 offres alignées sur le backoffice (**Gratuit** 0 FCFA à vie limité, **Pro Offline `P1`** 10 000 FCFA/an + 2 transferts/an sans Cloud, **Full Cloud `X1`** 25 000 FCFA/an jusqu'à 5 appareils avec Cloud), les boutons WhatsApp (`+223 65 97 20 00`) et le lien vers la politique de confidentialité.

### 6.2 Politique de confidentialité (`site-vitrine/privacy.html`)
- Hébergée en HTTPS sur **`https://atelierpro.crfdmali.org/privacy.html`** (ou `https://api-atelierpro.crfdmali.org/privacy.html`).
- Dans **Google Play Console** :
  1. Allez dans **Contenu de l'application → Politique de confidentialité** et collez l'URL HTTPS exacte.
  2. Allez dans **Sécurité des données (Data Safety)** et déclarez de façon cohérente : nom/email/téléphone, photos, données métier (si synchro Cloud activée), identifiant d'appareil (`device_uuid`), chiffrement en transit (HTTPS), aucun partage publicitaire, suppression possible sur demande via `crfd.mali@gmail.com`.

---

## 7. Commandes exactes pour générer le `.aab` (Android App Bundle)

⚠️ **Important** : le projet `android/` ne contient pas encore de fichier `gradlew` pré-généré. Choisissez l'une des deux méthodes ci-dessous :

### Étape préalable obligatoire (avant de compiler le `.aab`)
1. Ouvrez `android/app/src/main/java/com/atelierpro/couture/license/LicenseManager.kt` et remplacez `SECRET_KEY` par **exactement** la valeur de `LICENSE_SECRET` mise dans `secure/.env`.
2. Vérifiez que `android/app/src/main/java/com/atelierpro/couture/sync/SyncPreferences.kt` contient bien :
   `const val DEFAULT_BASE_URL = "https://api-atelierpro.crfdmali.org"`
3. Créez `android/keystore.properties` à partir de `android/keystore.properties.example` :
   ```bash
   cp android/keystore.properties.example android/keystore.properties
   ```
   Puis renseignez vos vraies valeurs (`storeFile=release-keystore.jks`, `storePassword=...`, `keyAlias=atelierpro-release`, `keyPassword=...`).

### Méthode A — En ligne de commande (recommandée)

**Linux / macOS :**
```bash
cd android

# 1) Si Gradle est installé sur votre machine, créez le wrapper une seule fois (facultatif) :
gradle wrapper

# 2) Lancer les tests unitaires (y compris SyncManagerTest), le lint et générer le .aab signé :
gradle testDebugUnitTest lintDebug bundleRelease
# (ou, une fois le wrapper généré :)
./gradlew testDebugUnitTest lintDebug bundleRelease
```

**Windows (PowerShell) :**
```powershell
cd android
gradle testDebugUnitTest lintDebug bundleRelease
# (ou, si le wrapper a été généré :)
.\gradlew.bat testDebugUnitTest lintDebug bundleRelease
```

**Fichier `.aab` généré à téléverser sur Google Play Console :**
```text
android/app/build/outputs/bundle/release/app-release.aab
```

**Vérifier que le `.aab` est bien signé avant envoi :**
```bash
jarsigner -verify -verbose -certs android/app/build/outputs/bundle/release/app-release.aab
```

### Méthode B — Via Android Studio (sans terminal)
1. Ouvrez le dossier `android/` dans **Android Studio** et laissez Gradle synchroniser.
2. Allez dans **Build → Generate Signed App Bundle / APK…**
3. Choisissez **Android App Bundle** → **Next**.
4. Sélectionnez `android/release-keystore.jks`, entrez les mots de passe et l'alias `atelierpro-release`.
5. Choisissez la variante **`release`** → **Create**.
6. Récupérez le fichier **`android/app/release/app-release.aab`** (ou `app/build/outputs/bundle/release/app-release.aab`) et téléversez-le dans Google Play Console (**Production** ou **Tests fermés**).

---

## 8. Vérifications post-déploiement & sauvegardes

### Tests serveur (`curl`)
```bash
# 1) API login : doit retourner HTTP 401 + en-tête X-RateLimit-Limit: 30
curl -i -X POST https://api-atelierpro.crfdmali.org/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"test@invalid.ml","password":"bad"}'

# 2) check_device sans jeton : doit retourner HTTP 401
curl -i -X POST https://api-atelierpro.crfdmali.org/api/check_device \
  -H "Content-Type: application/json" \
  -d '{"device_uuid":"test-uuid"}'

# 3) Fichiers sensibles : doivent retourner HTTP 403 ou 404
curl -I https://api-atelierpro.crfdmali.org/admin/config/db.php
curl -I https://api-atelierpro.crfdmali.org/admin/includes/auth.php
curl -I https://api-atelierpro.crfdmali.org/.htaccess
curl -I https://api-atelierpro.crfdmali.org/uploads/

# 4) Vitrine & Confidentialité : doivent retourner HTTP 200
curl -I https://atelierpro.crfdmali.org/
curl -I https://atelierpro.crfdmali.org/privacy.html
```

### Sauvegarde MySQL quotidienne (Cron cPanel, 03h00)
```bash
0 3 * * * mysqldump --single-transaction -u crfdmali_atelierpro_usr -p'VOTRE_MDP_MYSQL' crfdmali_atelierpro | gzip > /home/<votre_compte>/secure/backups/db_$(date +\%F).sql.gz && find /home/<votre_compte>/secure/backups/ -name 'db_*.sql.gz' -mtime +14 -delete
```

---

## 9. Checklist finale avant ouverture publique
- [ ] `secure/.env` créé (`chmod 600`) avec `JWT_SECRET` et `LICENSE_SECRET` uniques.
- [ ] `LICENSE_SECRET` identique dans `secure/.env` et `LicenseManager.kt`.
- [ ] Tous les `.htaccess` transférés et vérifiés (`403`/`404` sur les fichiers sensibles).
- [ ] 13 tables MySQL importées (`schema.sql`) et tâche cron de sauvegarde active.
- [ ] Compte éditeur créé et connexion réussie sur `https://api-atelierpro.crfdmali.org/admin/`.
- [ ] Vitrine en ligne et `privacy.html` accessible en HTTPS et déclarée dans Google Play Console.
- [ ] `.aab` généré, signé et vérifié (`jarsigner -verify`) après `testDebugUnitTest lintDebug`.
- [ ] Test réel sur 2 téléphones Android (inscription, commande + photo, hors-ligne, synchro, code WhatsApp généré depuis l'admin, activation, blocage d'appareil).
- [ ] *(Recommandé pour production en masse)* : planifier la migration de `LICENSE_SECRET` (symétrique) vers une signature asymétrique **Ed25519 / RSA**.
