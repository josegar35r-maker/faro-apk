<?php
session_start();
if (!isset($_SESSION['usuario_id'])) { header("Location: /intranet/auth/login.php"); exit; }

require_once "../../core/config.php";

$id = (int)($_GET['id'] ?? 0);
if (!$id) { header("Location: index.php"); exit; }

$stmt = $pdo->prepare("
    SELECT b.*, c1.nombre AS carrier_nombre, c2.nombre AS charterer_nombre
    FROM   brokerage_register b
    LEFT JOIN clientes c1 ON b.carrier_id   = c1.id
    LEFT JOIN clientes c2 ON b.charterer_id = c2.id
    WHERE  b.id = ?
");
$stmt->execute([$id]);
$b = $stmt->fetch(PDO::FETCH_ASSOC);
if (!$b) { header("Location: index.php"); exit; }

$fecha_hoy      = date('d \d\e F \d\e Y');
$sellers_broker = htmlspecialchars($b['carrier_nombre']   ?? '[SELLER\'S BROKER]');
$buyer          = htmlspecialchars($b['charterer_nombre'] ?? '[BUYER]');
$broker         = htmlspecialchars($b['broker']           ?? 'Maritime Nexus LLC');
$project        = htmlspecialchars($b['project_name']     ?? '');
$brok_ref       = htmlspecialchars($b['brokerage_ref']);
$pct            = $b['brokerage_pct'] ? (float)$b['brokerage_pct'] . '%' : '[___]%';
$brk_amount     = '';
if ($b['expected_brokerage']) $brk_amount = 'USD ' . number_format($b['expected_brokerage'], 2);
elseif ($b['brokerage_usd'])  $brk_amount = 'USD ' . number_format($b['brokerage_usd'], 2);
$payable_by  = ucfirst($b['payable_by'] ?? 'Buyer');
$pay_trigger = $b['payment_trigger'] ? htmlspecialchars($b['payment_trigger']) : 'upon successful completion of the sale and transfer of title (Closing)';

$subject_display = $b['cargo_type'] ?? ($b['cargo'] ?? '');
if ($b['cargo_description'] && $subject_display) $subject_display .= ' — ' . $b['cargo_description'];
elseif ($b['cargo_description']) $subject_display = $b['cargo_description'];

// Doc integrity hash (generado una sola vez, guardado en DB)
if (empty($b['doc_hash'])) {
    $new_hash = hash('sha256', 'MN_BRK_INTEGRITY_2026|' . $b['id'] . '|' . $b['brokerage_ref'] . '|' . ($b['creado_en'] ?? ''));
    try { $pdo->prepare("UPDATE brokerage_register SET doc_hash = ? WHERE id = ?")->execute([$new_hash, $b['id']]); } catch (Exception $e) {}
    $b['doc_hash'] = $new_hash;
}
$doc_id      = substr($b['doc_hash'], 0, 12);
$issued_date = !empty($b['creado_en']) ? date('M j, Y', strtotime($b['creado_en'])) : date('M j, Y');

// Datos del firmante (directo de DB)
$firmante_nombre = 'Maritime Nexus LLC';
$firmante_cargo  = 'Managing Member';
try {
    $uq = $pdo->prepare("SELECT nombre, cargo FROM usuarios WHERE id = ? LIMIT 1");
    $uq->execute([(int)($_SESSION['usuario_id'] ?? 0)]);
    $u = $uq->fetch(PDO::FETCH_ASSOC);
    if ($u['nombre']) $firmante_nombre = htmlspecialchars($u['nombre']);
    if ($u['cargo'])  $firmante_cargo  = htmlspecialchars($u['cargo']);
} catch (Exception $e) {}
$firmante_fecha = date('d M Y');

$route_display = '';
if ($b['pol'] && $b['pod']) {
    $route_display = $b['pol'];
    if ($b['pol_country']) $route_display .= ', ' . $b['pol_country'];
    $route_display .= ' → ' . $b['pod'];
    if ($b['pod_country']) $route_display .= ', ' . $b['pod_country'];
} elseif ($b['trade']) {
    $route_display = $b['trade'];
}

function hsc(?string $v, string $d = '—'): string {
    return $v !== null && $v !== '' ? htmlspecialchars($v) : $d;
}
?><!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>S&amp;P Brokerage Agreement – <?= $brok_ref ?></title>
<style>
  * { margin:0; padding:0; box-sizing:border-box; }
  body { font-family:'Times New Roman',Times,serif; font-size:11pt; color:#1a1a1a; background:#fff; }
  @page { margin:22mm; size:A4 portrait; }
  @media print { body { padding:0; } .no-print { display:none !important; } }
  @media screen { body { max-width:800px; margin:0 auto; padding:30px 44px; } }

  .no-print { background:#003a63; color:#fff; border:none; padding:9px 20px; border-radius:6px; font-size:13px; font-weight:700; cursor:pointer; margin-bottom:24px; display:inline-flex; align-items:center; gap:6px; text-decoration:none; }
  .no-print:hover { background:#0056b3; }

  .doc-header { display:flex; justify-content:space-between; align-items:flex-start; border-bottom:3px solid #003a63; padding-bottom:12px; margin-bottom:22px; }
  .company-name { font-size:16pt; font-weight:bold; color:#003a63; }
  .company-sub  { font-size:9pt; color:#666; margin-top:3px; }
  .doc-meta     { text-align:right; font-size:9.5pt; color:#555; line-height:1.6; }

  .doc-title { text-align:center; margin:14px 0 22px; padding-bottom:12px; border-bottom:1.5px solid #d0d0d0; }
  .doc-title h1 { font-size:16pt; font-weight:bold; text-transform:uppercase; color:#003a63; letter-spacing:2px; }
  .doc-title .subtitle { font-size:10pt; color:#666; margin-top:5px; }

  .recital { background:#f8f9fb; border-left:3px solid #003a63; padding:12px 16px; margin-bottom:20px; font-size:10.5pt; line-height:1.6; }
  .recital strong { color:#003a63; }

  .section { margin-bottom:18px; }
  .section h2 { font-size:11pt; font-weight:bold; color:#003a63; text-transform:uppercase; letter-spacing:.5px; border-bottom:1.5px solid #003a63; padding-bottom:4px; margin-bottom:10px; }
  .section p  { font-size:10.5pt; line-height:1.65; margin-bottom:8px; }
  .section ul { padding-left:20px; }
  .section ul li { font-size:10.5pt; line-height:1.65; margin-bottom:5px; }

  table.data { width:100%; border-collapse:collapse; margin-bottom:10px; }
  table.data td { padding:5px 8px; font-size:10.5pt; border-bottom:1px solid #e0e0e0; vertical-align:top; }
  table.data td:first-child { width:38%; color:#444; }
  table.data td:last-child  { font-weight:bold; }
  table.data tr:last-child td { border-bottom:none; }

  .highlight { background:#e8f0fe; border:1.5px solid #003a63; border-radius:6px; padding:10px 14px; margin:10px 0; font-size:11pt; font-weight:bold; color:#003a63; text-align:center; }

  .sig-table { width:100%; border-collapse:collapse; margin-top:28px; }
  .sig-table td { vertical-align:top; width:50%; padding:0 20px 0 0; }
  .sig-line  { border-bottom:1.5px solid #1a1a1a; margin-top:36px; margin-bottom:6px; }
  .sig-name  { font-size:10pt; font-weight:bold; }
  .sig-role  { font-size:9pt; color:#666; line-height:1.6; }

  .doc-footer { margin-top:26px; padding-top:8px; border-top:1px solid #d0d0d0; text-align:center; font-size:8.5pt; color:#888; line-height:1.5; }
</style>
</head>
<body>

<div style="margin-bottom:16px;">
  <button class="no-print" onclick="window.print()">🖨 Imprimir / Guardar PDF</button>
  &nbsp;&nbsp;
  <a href="ver.php?id=<?= $id ?>" class="no-print" style="background:#555;">← Volver</a>
</div>

<div class="doc-header">
  <div>
    <div class="company-name">MARITIME NEXUS LLC</div>
    <div class="company-sub">Maritime Brokerage &amp; Shipping Services</div>
  </div>
  <div class="doc-meta">
    Ref.: <strong><?= $brok_ref ?></strong><br>
    Date: <?= $fecha_hoy ?><br>
    Document: Sale &amp; Purchase Brokerage Agreement
  </div>
</div>

<div class="doc-title">
  <h1>Sale &amp; Purchase Brokerage Agreement</h1>
  <div class="subtitle">
    This agreement is entered into between the parties named herein with respect to the
    brokerage services rendered by Maritime Nexus LLC in connection with the vessel sale and purchase transaction described below.
  </div>
</div>

<div class="recital">
  <strong>THIS SALE &amp; PURCHASE BROKERAGE AGREEMENT</strong> is made on <?= $fecha_hoy ?>, between:<br><br>
  <strong>(1) <?= $broker ?></strong> ("the Broker"), a maritime brokerage company acting as Buyer's Broker in this vessel acquisition; and<br><br>
  <strong>(2) <?= $sellers_broker ?></strong>, acting as Broker for the Sellers; and<br><br>
  <strong>(3) <?= $buyer ?></strong> ("the Buyer").<br><br>
  Together referred to as "the Parties" in connection with the following vessel sale and purchase transaction:
  <strong><?= $project ?></strong> (Reference: <strong><?= $brok_ref ?></strong>).
</div>

<div class="section">
  <h2>1. Appointment of Broker</h2>
  <p>
    The Buyer hereby acknowledges and confirms the appointment of
    <strong><?= $broker ?></strong> as <?= $b['relationship_type'] ? htmlspecialchars($b['relationship_type']) : 'exclusive' ?> maritime broker
    for the vessel sale and purchase transaction described herein. The Broker has introduced the parties to each other
    and has been instrumental in negotiating the terms of the Purchase Agreement.
  </p>
</div>

<div class="section">
  <h2>2. Description of the Transaction</h2>
  <table class="data">
    <?php if ($b['project_name']): ?><tr><td>Operation</td><td><?= htmlspecialchars($b['project_name']) ?></td></tr><?php endif; ?>
    <?php if ($b['business_line']): ?><tr><td>Business Line</td><td><?= hsc($b['business_line']) ?></td></tr><?php endif; ?>
    <?php if ($b['operation_type']): ?><tr><td>Transaction Type</td><td><?= hsc($b['operation_type']) ?></td></tr><?php endif; ?>
    <?php if ($subject_display): ?><tr><td>Subject Matter</td><td><?= htmlspecialchars($subject_display) ?></td></tr><?php endif; ?>
    <?php if ($b['vessel_type'] || $b['vessel']): ?>
    <tr><td>Vessel</td><td><?= hsc($b['vessel_type'],'') ?><?= $b['vessel'] ? ($b['vessel_type'] ? ' – ' : '') . hsc($b['vessel']) : '' ?></td></tr>
    <?php endif; ?>
    <?php if ($route_display): ?><tr><td>Delivery Location</td><td><?= htmlspecialchars($route_display) ?></td></tr><?php endif; ?>
    <?php if ($b['loading_terminal'] || $b['discharge_terminal']): ?>
    <tr><td>Delivery Port(s)</td><td><?= hsc($b['loading_terminal'],'') ?><?= ($b['loading_terminal'] && $b['discharge_terminal']) ? ' / ' : '' ?><?= hsc($b['discharge_terminal'],'') ?></td></tr>
    <?php endif; ?>
    <?php if ($b['laycan']): ?><tr><td>Expected Delivery</td><td><?= hsc($b['laycan']) ?></td></tr><?php endif; ?>
    <?php if ($b['incoterm']): ?><tr><td>Terms</td><td><?= hsc($b['incoterm']) ?></td></tr><?php endif; ?>
    <?php if ($b['freight_basis']): ?><tr><td>Price Basis</td><td><?= hsc($b['freight_basis']) ?></td></tr><?php endif; ?>
    <?php if ($b['freight_volume'] && $b['freight_amount']): ?>
    <tr><td>Purchase Price</td><td><?= hsc($b['freight_currency'],'USD') ?> <?= number_format($b['freight_amount'],4) ?> / <?= hsc($b['freight_volume_unit'],'Units') ?> × <?= number_format($b['freight_volume'],0) ?> <?= hsc($b['freight_volume_unit'],'Units') ?></td></tr>
    <?php elseif ($b['freight_amount']): ?>
    <tr><td>Purchase Price</td><td><?= hsc($b['freight_currency'],'USD') ?> <?= number_format($b['freight_amount'],2) ?></td></tr>
    <?php endif; ?>
    <?php if ($b['freight_total_value']): ?>
    <tr><td>Agreed Purchase Price</td><td><?= hsc($b['freight_currency'],'USD') ?> <?= number_format($b['freight_total_value'],2) ?></td></tr>
    <?php endif; ?>
  </table>
</div>

<div class="section">
  <h2>3. Brokerage Commission</h2>
  <p>
    In consideration of the brokerage services rendered by the Broker, the Parties agree to pay
    a brokerage commission as follows:
  </p>
  <?php if ($b['brokerage_pct']): ?>
  <p>Commission Rate: <strong><?= $pct ?></strong> of the Purchase Price<?= $b['brokerage_type'] && $b['brokerage_type'] !== '%' ? ' (' . htmlspecialchars($b['brokerage_type']) . ')' : '' ?>.</p>
  <?php endif; ?>
  <?php if ($brk_amount): ?>
  <div class="highlight">Total Brokerage Commission: <?= $brk_amount ?></div>
  <?php endif; ?>
  <p>
    The brokerage commission is payable by the <strong><?= $payable_by ?></strong> to the Broker.
    Payment shall be due <strong><?= $pay_trigger ?></strong>.
    <?= $b['brokerage_payment_terms'] ? 'Payment terms: ' . htmlspecialchars(
        str_ireplace(['Upon Fixture', 'upon fixture'], 'Upon Closing', $b['brokerage_payment_terms'])
    ) . ($b['brokerage_payment_custom'] ? ' — ' . htmlspecialchars($b['brokerage_payment_custom']) : '') . '.' : '' ?>
  </p>
  <?php if ($b['loi_ref'] || $b['quo_ref']): ?>
  <p>
    Cross-references:
    <?= $b['loi_ref'] ? 'LOI ' . htmlspecialchars($b['loi_ref']) . '. ' : '' ?>
    <?= $b['quo_ref'] ? 'Quotation ' . htmlspecialchars($b['quo_ref']) . '.' : '' ?>
  </p>
  <?php endif; ?>
</div>

<?php if ($b['bank_name'] || $b['bank_account']): ?>
<div class="section">
  <h2>4. Payment Instructions</h2>
  <p>Brokerage commission shall be remitted by wire transfer to the following account:</p>
  <table class="data">
    <?php foreach (['Beneficiary'=>'bank_beneficiary','Bank'=>'bank_name','Account No.'=>'bank_account','SWIFT / BIC'=>'bank_swift','ABA / Routing'=>'bank_aba'] as $lbl => $f): ?>
      <?php if ($b[$f] ?? null): ?><tr><td><?= $lbl ?></td><td><?= hsc($b[$f]) ?></td></tr><?php endif; ?>
    <?php endforeach; ?>
  </table>
</div>
<?php $sec_gp = 5; else: $sec_gp = 4; endif; ?>

<div class="section">
  <h2><?= $sec_gp ?>. General Provisions</h2>
  <ul>
    <li><strong>Confidentiality.</strong> The terms and conditions of this Agreement are strictly private and confidential between the Parties and shall not be disclosed to any third party without prior written consent of the Broker.</li>
    <li><strong>Entire Agreement.</strong> This Agreement constitutes the entire agreement between the Parties with respect to the brokerage services described herein and supersedes all prior discussions, negotiations or representations.</li>
    <li><strong>Amendments.</strong> No amendment or modification of this Agreement shall be valid unless made in writing and signed by all Parties.</li>
    <li><strong>Broker's Role.</strong> The Broker acts solely as an intermediary in facilitating this vessel sale and purchase transaction. The Broker is not a party to the Memorandum of Agreement or any contract of sale entered into between the Seller and Buyer.</li>
    <li><strong>Governing Law &amp; Jurisdiction.</strong> This Agreement shall be governed by and construed in accordance with English Law. Any disputes shall be submitted to the exclusive jurisdiction of the English courts in London.</li>
  </ul>
</div>

<p style="font-size:10.5pt;margin-top:16px;">
  IN WITNESS WHEREOF, the Parties have executed this Agreement as of the date first written above.
</p>

<table class="sig-table">
  <tr>
    <td>
      <div class="sig-line"></div>
      <div class="sig-name">Maritime Nexus LLC</div>
      <div class="sig-role">Buyer's Broker: <?= $broker ?><br>Name: <?= $firmante_nombre ?><br>Title: <?= $firmante_cargo ?><br>Date: <?= $firmante_fecha ?></div>
    </td>
    <td>
      <div class="sig-line"></div>
      <div class="sig-name"><?= $sellers_broker ?></div>
      <div class="sig-role">Seller's Broker<br>Name: ___________________________<br>Title: ___________________________<br>Date: ___________________________</div>
    </td>
  </tr>
  <tr>
    <td style="padding-top:28px;" colspan="2">
      <div class="sig-line" style="max-width:48%;"></div>
      <div class="sig-name"><?= $buyer ?></div>
      <div class="sig-role">Buyer<br>Name: ___________________________<br>Title: ___________________________<br>Date: ___________________________</div>
    </td>
  </tr>
</table>

<div class="doc-footer">
  Doc ID: <?= $doc_id ?> &nbsp;·&nbsp; Issued: <?= $issued_date ?><br>
  Maritime Nexus LLC – Connecting Oceans &amp; Creating Maritime Solutions<br>
  www.maritimenexus.com
</div>

</body>
</html>
