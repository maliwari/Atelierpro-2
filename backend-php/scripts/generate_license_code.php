<?php
declare(strict_types=1);

/**
 * Outil CLI Administrateur AtelierPro : Génération de codes d'activation WhatsApp hors-ligne.
 * Lit automatiquement LICENSE_SECRET depuis secure/.env ou .env.
 *
 * Usage :
 *   php scripts/generate_license_code.php ATEL-8K2M P1
 *   php scripts/generate_license_code.php ATEL-8K2M X1 2026-12
 */

if (PHP_SAPI !== 'cli') {
    fwrite(STDERR, "Ce script doit être exécuté en ligne de commande (CLI).\n");
    exit(1);
}

$coreRoot = dirname(__DIR__);
require_once $coreRoot . '/config/Config.php';

use App\Config\Config;

Config::loadAuto($coreRoot);
$secret = Config::get('LICENSE_SECRET', 'AtelierPro_M@li_2026!HMAC#Key_v1');

$workshopId = strtoupper(trim($argv[1] ?? ''));
$duration   = strtoupper(trim($argv[2] ?? 'P1'));
$yearMonth  = trim($argv[3] ?? gmdate('Y-m'));

if ($workshopId === '' || !in_array($duration, ['P1', 'X1'], true)) {
    fwrite(STDOUT, "Usage : php scripts/generate_license_code.php <ID_ATELIER> <P1|X1> [YYYY-MM]\n");
    fwrite(STDOUT, "  P1 = Pro Offline (10 000 FCFA/an, 1 appareil hors-ligne + 2 transferts/an)\n");
    fwrite(STDOUT, "  X1 = Full Cloud  (25 000 FCFA/an, 5 appareils + Synchro Cloud + support)\n");
    exit(1);
}

$payload = "{$workshopId}-{$duration}-{$yearMonth}";
$hmacHex = hash_hmac('sha256', $payload, $secret);
$sig6    = strtoupper(substr($hmacHex, 0, 6));
$code    = "{$duration}-{$sig6}";
$label   = $duration === 'X1'
    ? 'Full Cloud — 25 000 FCFA/an (5 appareils + Cloud)'
    : 'Pro Offline — 10 000 FCFA/an (1 appareil + 2 transferts/an)';

fwrite(STDOUT, "Atelier  : {$workshopId}\n");
fwrite(STDOUT, "Mois     : {$yearMonth}\n");
fwrite(STDOUT, "Formule  : {$label} ({$duration})\n");
fwrite(STDOUT, "Durée    : 365 jours\n");
fwrite(STDOUT, "Code     : {$code}\n");
