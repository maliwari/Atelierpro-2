<?php
declare(strict_types=1);

require_once dirname(__DIR__) . '/includes/auth.php';
require_once dirname(__DIR__) . '/includes/layout.php';

$admin = require_admin();
$pdo   = admin_db();

$atelierId = (int) ($_GET['id'] ?? $_POST['atelier_id'] ?? 0);
if ($atelierId <= 0) {
    set_flash('danger', 'Atelier introuvable.');
    header('Location: ateliers.php');
    exit;
}

if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    verify_csrf();
    $action = (string) ($_POST['action'] ?? '');

    if ($action === 'update_quota') {
        $maxApp = max(1, min(50, (int) ($_POST['max_appareils'] ?? 2)));
        $codeAt = strtoupper(trim((string) ($_POST['code_atelier'] ?? '')));
        if ($codeAt !== '' && !preg_match('/^ATEL-[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{4}$/', $codeAt)) {
            set_flash('danger', 'Format de code atelier invalide (attendu : ATEL-XXXX).');
        } else {
            try {
                $stmt = $pdo->prepare(
                    'UPDATE ateliers SET max_appareils = :max_app, code_atelier = COALESCE(NULLIF(:code, \'\'), code_atelier) WHERE id = :id'
                );
                $stmt->execute([
                    ':max_app' => $maxApp,
                    ':code'    => $codeAt,
                    ':id'      => $atelierId,
                ]);
                set_flash('success', "Quota mis à jour ({$maxApp} appareil(s) max).");
            } catch (Throwable $e) {
                set_flash('danger', 'Impossible de mettre à jour : ce code atelier est déjà utilisé par un autre compte.');
            }
        }
    } elseif ($action === 'toggle_device') {
        $deviceId = (int) ($_POST['device_id'] ?? 0);
        $nextStatus = ($_POST['next_status'] ?? 'bloque') === 'autorise' ? 'autorise' : 'bloque';
        $stmt = $pdo->prepare('UPDATE appareils SET statut = :statut WHERE id = :did AND atelier_id = :aid');
        $stmt->execute([':statut' => $nextStatus, ':did' => $deviceId, ':aid' => $atelierId]);
        set_flash('success', $nextStatus === 'autorise' ? 'Appareil autorisé.' : 'Appareil bloqué.');
    } elseif ($action === 'delete_device') {
        $deviceId = (int) ($_POST['device_id'] ?? 0);
        $stmt = $pdo->prepare('DELETE FROM appareils WHERE id = :did AND atelier_id = :aid');
        $stmt->execute([':did' => $deviceId, ':aid' => $atelierId]);
        set_flash('success', 'Appareil supprimé (emplacement libéré).');
    } elseif ($action === 'transfer_license') {
        $newCode = strtoupper(trim((string) ($_POST['new_code_atelier'] ?? '')));
        if (!preg_match('/^ATEL-[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{4}$/', $newCode)) {
            set_flash('danger', 'Nouveau code atelier invalide (format attendu : ATEL-XXXX).');
        } else {
            try {
                $pdo->beginTransaction();

                $lockStmt = $pdo->prepare(
                    'SELECT id, nom_atelier, telephone, code_atelier, plan_abonnement, date_expiration, transferts_utilises, max_transferts
                     FROM ateliers WHERE id = :id LIMIT 1 FOR UPDATE'
                );
                $lockStmt->execute([':id' => $atelierId]);
                $current = $lockStmt->fetch();

                if ($current === false) {
                    $pdo->rollBack();
                    set_flash('danger', 'Atelier introuvable.');
                } else {
                    $plan = (string) ($current['plan_abonnement'] ?? 'free');
                    $oldCode = strtoupper((string) ($current['code_atelier'] ?? ''));
                    $expRaw = $current['date_expiration'] ? (string) $current['date_expiration'] : '';
                    $expTs = $expRaw !== '' ? strtotime($expRaw . ' UTC') : false;
                    $usedTransfers = (int) ($current['transferts_utilises'] ?? 0);
                    $defaultMaxTransfers = $plan === 'atelier_plus' ? 5 : ($plan === 'pro' ? 2 : 0);
                    $maxTransfers = (int) ($current['max_transferts'] ?? $defaultMaxTransfers);
                    if ($plan !== 'free' && $maxTransfers <= 0) {
                        $maxTransfers = $defaultMaxTransfers;
                    }

                    if (!in_array($plan, ['pro', 'atelier_plus'], true)) {
                        $pdo->rollBack();
                        set_flash('danger', 'Le transfert de licence est réservé aux formules Pro Offline (P1) et Full Cloud (X1).');
                    } elseif ($expTs === false || $expTs < time()) {
                        $pdo->rollBack();
                        set_flash('danger', 'Impossible de transférer une licence expirée. Veuillez d\'abord renouveler l\'abonnement.');
                    } elseif ($usedTransfers >= $maxTransfers) {
                        $pdo->rollBack();
                        set_flash('danger', "Quota annuel de transferts atteint ({$usedTransfers} / {$maxTransfers}).");
                    } elseif ($newCode === $oldCode) {
                        $pdo->rollBack();
                        set_flash('danger', 'Le nouvel identifiant doit être différent de l\'ancien code atelier.');
                    } else {
                        $dupStmt = $pdo->prepare('SELECT id FROM ateliers WHERE code_atelier = :code AND id != :id LIMIT 1');
                        $dupStmt->execute([':code' => $newCode, ':id' => $atelierId]);
                        if ($dupStmt->fetch() !== false) {
                            $pdo->rollBack();
                            set_flash('danger', "Le code {$newCode} est déjà associé à un autre atelier.");
                        } else {
                            $formulaCode = $plan === 'atelier_plus' ? 'X1' : 'P1';
                            $replacementCode = compute_license_code($newCode, $formulaCode);
                            $refNote = mb_substr("TRANSFERT {$oldCode} -> {$newCode}", 0, 120);

                            $upd = $pdo->prepare(
                                'UPDATE ateliers
                                 SET code_atelier = :new_code,
                                     transferts_utilises = transferts_utilises + 1
                                 WHERE id = :id'
                            );
                            $upd->execute([':new_code' => $newCode, ':id' => $atelierId]);

                            $logStmt = $pdo->prepare(
                                'INSERT INTO licences_codes
                                 (atelier_id, code_genere, formule, jours_ajoutes, montant_fcfa, mode_paiement, reference_transaction, created_by_admin_id)
                                 VALUES (:aid, :code, \'TR\', 0, 0, \'Espèces\', :ref, :admin_id)'
                            );
                            $logStmt->execute([
                                ':aid'      => $atelierId,
                                ':code'     => $replacementCode,
                                ':ref'      => $refNote,
                                ':admin_id' => (int) ($admin['id'] ?? 0) ?: null,
                            ]);

                            // Libère les anciens appareils afin d'éviter un blocage de quota sur le nouveau téléphone
                            $delDev = $pdo->prepare('DELETE FROM appareils WHERE atelier_id = :aid');
                            $delDev->execute([':aid' => $atelierId]);

                            $pdo->commit();

                            $expDateLabel = substr($expRaw, 0, 10);
                            $planLabel = $plan === 'atelier_plus' ? 'Full Cloud' : 'Pro Offline';
                            $dataHint = $plan === 'atelier_plus'
                                ? 'Connectez-vous au Cloud sur votre nouvel appareil pour restaurer vos données.'
                                : 'Rappel : sans Cloud, restaurez votre sauvegarde locale (.zip) pour retrouver vos anciennes données.';
                            $waText = "Bonjour {$current['nom_atelier']}, suite à votre demande de transfert AtelierPro ({$planLabel}), "
                                . "votre nouvel identifiant est {$newCode}. Code d'activation (échéance conservée au {$expDateLabel}) : "
                                . "{$replacementCode}. {$dataHint}";

                            $_SESSION['last_transfer_result'] = [
                                'atelier_id'       => $atelierId,
                                'old_code'         => $oldCode,
                                'new_code'         => $newCode,
                                'replacement_code' => $replacementCode,
                                'formula'          => $formulaCode,
                                'plan_label'       => $planLabel,
                                'exp_date'         => $expDateLabel,
                                'transfers_used'   => $usedTransfers + 1,
                                'transfers_max'    => $maxTransfers,
                                'wa_url'           => wa_url((string) ($current['telephone'] ?? ''), $waText),
                            ];

                            set_flash('success', "Licence transférée vers {$newCode} ({$usedTransfers}/{$maxTransfers} → " . ($usedTransfers + 1) . "/{$maxTransfers}).");
                        }
                    }
                }
            } catch (Throwable $e) {
                if ($pdo->inTransaction()) {
                    $pdo->rollBack();
                }
                set_flash('danger', 'Erreur lors du transfert de licence. Vérifiez le code et réessayez.');
            }
        }
    }

    header('Location: atelier_details.php?id=' . $atelierId);
    exit;
}

$stmt = $pdo->prepare('SELECT * FROM ateliers WHERE id = :id LIMIT 1');
$stmt->execute([':id' => $atelierId]);
$atelier = $stmt->fetch();

if ($atelier === false) {
    set_flash('danger', 'Atelier inexistant.');
    header('Location: ateliers.php');
    exit;
}

$devStmt = $pdo->prepare('SELECT * FROM appareils WHERE atelier_id = :id ORDER BY last_seen_at DESC');
$devStmt->execute([':id' => $atelierId]);
$appareils = $devStmt->fetchAll();

$histStmt = $pdo->prepare(
    'SELECT lc.*, adm.nom AS admin_nom
     FROM licences_codes lc
     LEFT JOIN admins adm ON adm.id = lc.created_by_admin_id
     WHERE lc.atelier_id = :id
     ORDER BY lc.created_at DESC'
);
$histStmt->execute([':id' => $atelierId]);
$historique = $histStmt->fetchAll();

$planAbonnement = (string) ($atelier['plan_abonnement'] ?? 'free');
$planDisplay = match ($planAbonnement) {
    'pro'          => 'Pro Offline (P1)',
    'atelier_plus' => 'Full Cloud (X1)',
    default        => 'Gratuit',
};
$isFreePlan = $planAbonnement === 'free';
$st = $isFreePlan
    ? ['label' => 'Gratuit', 'badge' => 'secondary', 'days_left' => 0]
    : atelier_status($atelier['date_expiration']);

$transfersUsed = (int) ($atelier['transferts_utilises'] ?? 0);
$transfersMax = (int) ($atelier['max_transferts'] ?? ($planAbonnement === 'atelier_plus' ? 5 : ($planAbonnement === 'pro' ? 2 : 0)));
if ($isFreePlan) {
    $transfersMax = 0;
}
$expTsForTransfer = !empty($atelier['date_expiration']) ? strtotime((string) $atelier['date_expiration'] . ' UTC') : false;
$canTransfer = !$isFreePlan && $expTsForTransfer !== false && $expTsForTransfer >= time() && $transfersUsed < $transfersMax;

$transferResult = null;
if (isset($_SESSION['last_transfer_result']) && (int) ($_SESSION['last_transfer_result']['atelier_id'] ?? 0) === $atelierId) {
    $transferResult = $_SESSION['last_transfer_result'];
    unset($_SESSION['last_transfer_result']);
}

render_admin_header('Fiche Atelier — ' . $atelier['nom_atelier'], 'ateliers', $admin);
?>

<div class="mb-3">
  <a href="ateliers.php" class="text-decoration-none small text-muted">← Retour à la liste des ateliers</a>
</div>

<?php if ($transferResult !== null): ?>
  <div class="alert alert-success border d-flex flex-wrap justify-content-between align-items-center gap-3 mb-4">
    <div>
      <div class="fw-bold mb-1">
        <i class="bi bi-arrow-repeat me-1"></i> Licence régénérée avec succès (<?= e($transferResult['old_code']) ?> → <?= e($transferResult['new_code']) ?>)
      </div>
      <div class="small">
        Code d'activation de remplacement (<strong><?= e($transferResult['formula']) ?></strong>, échéance conservée au <span class="mono"><?= e($transferResult['exp_date']) ?></span>) :
        <span class="mono fs-5 fw-bold text-dark ms-1"><?= e($transferResult['replacement_code']) ?></span>
        <span class="text-muted ms-2">(transfert <?= (int) $transferResult['transfers_used'] ?> / <?= (int) $transferResult['transfers_max'] ?>)</span>
      </div>
      <?php if ($planAbonnement === 'pro'): ?>
        <div class="small text-warning-emphasis mt-1">
          <i class="bi bi-exclamation-triangle-fill me-1"></i> Formule Pro Offline sans Cloud : rappelez au client de restaurer son fichier de sauvegarde locale (.zip).
        </div>
      <?php endif; ?>
    </div>
    <a href="<?= e($transferResult['wa_url']) ?>" target="_blank" rel="noopener noreferrer" class="btn btn-success btn-sm">
      <i class="bi bi-whatsapp me-1"></i> Envoyer sur WhatsApp
    </a>
  </div>
<?php endif; ?>

<div class="d-flex flex-wrap justify-content-between align-items-start gap-3 mb-4">
  <div>
    <div class="d-flex align-items-center gap-2 flex-wrap">
      <h1 class="h3 fw-bold mb-0"><?= e($atelier['nom_atelier']) ?></h1>
      <span class="badge text-bg-<?= e($st['badge']) ?>"><?= e($st['label']) ?></span>
    </div>
    <div class="text-muted small mt-1">
      <span class="mono fw-semibold text-primary"><?= e($atelier['code_atelier'] ?: 'Non défini') ?></span> ·
      <span><?= e($atelier['telephone']) ?></span> ·
      <span><?= e($atelier['email']) ?></span>
    </div>
  </div>
  <div class="d-flex gap-2">
    <a href="generer_code.php?atelier_id=<?= (int) $atelier['id'] ?>" class="btn btn-indigo">
      <i class="bi bi-key-fill me-1"></i> Générer un code / Prolonger
    </a>
  </div>
</div>

<div class="row g-3 mb-4">
  <!-- Informations licence & quota appareils -->
  <div class="col-12 col-lg-5">
    <div class="card-clean p-4 h-100">
      <h2 class="h6 fw-bold mb-3">Licence &amp; Quota d'appareils</h2>
      <dl class="row small mb-3">
        <dt class="col-5 text-muted">Plan actuel</dt>
        <dd class="col-7 fw-semibold"><?= e($planDisplay) ?></dd>

        <dt class="col-5 text-muted">Date d'expiration</dt>
        <dd class="col-7 mono fw-semibold">
          <?php if ($isFreePlan): ?>
            Illimitée (Gratuit)
          <?php else: ?>
            <?= $atelier['date_expiration'] ? e(substr((string) $atelier['date_expiration'], 0, 16)) : 'Expiré / Aucune' ?>
            <?php if ($st['days_left'] > 0): ?>
              <span class="text-muted">(<?= $st['days_left'] ?> j)</span>
            <?php endif; ?>
          <?php endif; ?>
        </dd>

        <dt class="col-5 text-muted">Appareils liés</dt>
        <dd class="col-7 mono"><?= count($appareils) ?> / <?= (int) $atelier['max_appareils'] ?></dd>

        <dt class="col-5 text-muted">Transferts annuels</dt>
        <dd class="col-7 mono"><?= $isFreePlan ? 'Non inclus' : ($transfersUsed . ' / ' . $transfersMax) ?></dd>
      </dl>

      <form method="post" class="border-top pt-3 vstack gap-2">
        <input type="hidden" name="csrf_token" value="<?= e(csrf_token()) ?>">
        <input type="hidden" name="atelier_id" value="<?= (int) $atelier['id'] ?>">
        <input type="hidden" name="action" value="update_quota">

        <div class="row g-2">
          <div class="col-6">
            <label class="form-label small fw-semibold mb-1">Code Atelier</label>
            <input type="text" name="code_atelier" class="form-control form-control-sm mono text-uppercase" value="<?= e($atelier['code_atelier'] ?? '') ?>" placeholder="ATEL-XXXX">
          </div>
          <div class="col-6">
            <label class="form-label small fw-semibold mb-1">Quota max_appareils</label>
            <input type="number" name="max_appareils" class="form-control form-control-sm" min="1" max="50" value="<?= (int) $atelier['max_appareils'] ?>" required>
          </div>
        </div>
        <button type="submit" class="btn btn-outline-dark btn-sm mt-1">
          <i class="bi bi-save me-1"></i> Modifier le quota d'appareils
        </button>
      </form>

      <div class="border-top mt-3 pt-3">
        <h3 class="h6 fw-bold mb-1">Régénérer / Transférer la licence</h3>
        <p class="text-muted small mb-2">
          En cas de perte ou changement de téléphone, transfère la licence payante vers un nouveau code <span class="mono">ATEL-XXXX</span> sans prolonger l'échéance et libère les anciens appareils.
        </p>
        <?php if ($canTransfer): ?>
          <form method="post" class="vstack gap-2" onsubmit="return confirm('Transférer cette licence vers le nouveau téléphone et supprimer les anciens appareils liés ?');">
            <input type="hidden" name="csrf_token" value="<?= e(csrf_token()) ?>">
            <input type="hidden" name="atelier_id" value="<?= (int) $atelier['id'] ?>">
            <input type="hidden" name="action" value="transfer_license">
            <div>
              <label class="form-label small fw-semibold mb-1">Nouveau code atelier (affiché sur le nouveau téléphone)</label>
              <input type="text" name="new_code_atelier" class="form-control form-control-sm mono text-uppercase" placeholder="Ex : ATEL-9K4M" pattern="ATEL-[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{4}" required>
            </div>
            <button type="submit" class="btn btn-warning btn-sm fw-semibold">
              <i class="bi bi-arrow-repeat me-1"></i> Régénérer / Transférer (<?= $transfersUsed ?> / <?= $transfersMax ?> utilisé(s))
            </button>
          </form>
        <?php else: ?>
          <div class="small text-muted bg-light rounded p-2 border">
            <?php if ($isFreePlan): ?>
              Transfert non disponible sur le plan Gratuit.
            <?php elseif ($expTsForTransfer === false || $expTsForTransfer < time()): ?>
              Licence expirée : renouvelez d'abord l'abonnement avant transfert.
            <?php else: ?>
              Quota annuel de transferts atteint (<?= $transfersUsed ?> / <?= $transfersMax ?>).
            <?php endif; ?>
          </div>
        <?php endif; ?>
      </div>
    </div>
  </div>

  <!-- Appareils enregistrés -->
  <div class="col-12 col-lg-7">
    <div class="card-clean h-100">
      <div class="p-3 border-bottom d-flex justify-content-between align-items-center">
        <h2 class="h6 fw-bold mb-0">Appareils liés (<?= count($appareils) ?> / <?= (int) $atelier['max_appareils'] ?>)</h2>
        <span class="small text-muted">Changement de téléphone : supprimez l'ancien</span>
      </div>
      <div class="table-responsive">
        <table class="table table-hover align-middle mb-0">
          <thead class="table-light small text-muted">
            <tr>
              <th>Appareil</th>
              <th>UUID</th>
              <th>Dernière synchro</th>
              <th>Statut</th>
              <th class="text-end">Actions</th>
            </tr>
          </thead>
          <tbody>
            <?php if ($appareils === []): ?>
              <tr>
                <td colspan="5" class="text-center text-muted py-4">Aucun appareil encore enregistré via l'API.</td>
              </tr>
            <?php else: ?>
              <?php foreach ($appareils as $dev): ?>
                <?php $isAuth = $dev['statut'] === 'autorise'; ?>
                <tr>
                  <td>
                    <div class="fw-semibold small"><?= e($dev['device_name']) ?></div>
                    <div class="text-muted" style="font-size:11px;"><?= e($dev['platform']) ?></div>
                  </td>
                  <td class="mono small text-muted"><?= e(substr((string) $dev['device_uuid'], 0, 14)) ?>…</td>
                  <td class="mono small"><?= e(substr((string) $dev['last_seen_at'], 0, 16)) ?></td>
                  <td>
                    <span class="badge text-bg-<?= $isAuth ? 'success' : 'danger' ?>">
                      <?= $isAuth ? 'Autorisé' : 'Bloqué' ?>
                    </span>
                  </td>
                  <td class="text-end text-nowrap">
                    <form method="post" class="d-inline">
                      <input type="hidden" name="csrf_token" value="<?= e(csrf_token()) ?>">
                      <input type="hidden" name="atelier_id" value="<?= (int) $atelier['id'] ?>">
                      <input type="hidden" name="action" value="toggle_device">
                      <input type="hidden" name="device_id" value="<?= (int) $dev['id'] ?>">
                      <input type="hidden" name="next_status" value="<?= $isAuth ? 'bloque' : 'autorise' ?>">
                      <button type="submit" class="btn btn-sm btn-outline-<?= $isAuth ? 'warning' : 'success' ?>">
                        <?= $isAuth ? 'Bloquer' : 'Autoriser' ?>
                      </button>
                    </form>
                    <form method="post" class="d-inline ms-1" onsubmit="return confirm('Supprimer cet appareil ?');">
                      <input type="hidden" name="csrf_token" value="<?= e(csrf_token()) ?>">
                      <input type="hidden" name="atelier_id" value="<?= (int) $atelier['id'] ?>">
                      <input type="hidden" name="action" value="delete_device">
                      <input type="hidden" name="device_id" value="<?= (int) $dev['id'] ?>">
                      <button type="submit" class="btn btn-sm btn-outline-danger" title="Supprimer l'appareil">
                        <i class="bi bi-trash"></i>
                      </button>
                    </form>
                  </td>
                </tr>
              <?php endforeach; ?>
            <?php endif; ?>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</div>

<!-- Historique des codes générés -->
<div class="card-clean">
  <div class="p-3 border-bottom">
    <h2 class="h6 fw-bold mb-0">Historique des codes &amp; paiements de cet atelier</h2>
  </div>
  <div class="table-responsive">
    <table class="table table-hover align-middle mb-0">
      <thead class="table-light small text-muted">
        <tr>
          <th>Date</th>
          <th>Code généré</th>
          <th>Formule</th>
          <th>Mode paiement</th>
          <th>Référence</th>
          <th class="text-end">Montant</th>
        </tr>
      </thead>
      <tbody>
        <?php if ($historique === []): ?>
          <tr>
            <td colspan="6" class="text-center text-muted py-4">Aucun paiement enregistré pour cet atelier.</td>
          </tr>
        <?php else: ?>
          <?php foreach ($historique as $h): ?>
            <tr>
              <td class="mono small"><?= e(substr((string) $h['created_at'], 0, 16)) ?></td>
              <td class="mono fw-bold text-primary"><?= e($h['code_genere']) ?></td>
              <td><span class="badge text-bg-light border"><?= e($h['formule']) ?> (+<?= (int) $h['jours_ajoutes'] ?> j)</span></td>
              <td class="small"><?= e($h['mode_paiement']) ?></td>
              <td class="mono small"><?= e($h['reference_transaction'] ?: '—') ?></td>
              <td class="text-end mono fw-semibold"><?= e(format_fcfa($h['montant_fcfa'])) ?></td>
            </tr>
          <?php endforeach; ?>
        <?php endif; ?>
      </tbody>
    </table>
  </div>
</div>

<?php render_admin_footer(); ?>
