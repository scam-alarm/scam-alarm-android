#!/usr/bin/env node
// =============================================================
// SCAM ALARM - content.js Safety Test Suite  v1.0
// Run BEFORE installing any new content.js:
//   node test_content.js path/to/content.js
// =============================================================

const fs = require('fs');
const { execSync } = require('child_process');

const file = process.argv[2];
if (!file) { console.error('Usage: node test_content.js path/to/content.js'); process.exit(1); }

const content = fs.readFileSync(file, 'utf8');
let passed = 0, failed = 0;

function check(name, ok, fix) {
  if (ok) { console.log('  ✓  ' + name); passed++; }
  else     { console.log('  ✗  FAIL: ' + name); console.log('     FIX: ' + fix); failed++; }
}

function has(str) { return content.indexOf(str) > -1; }

console.log('\n=== SCAM ALARM content.js Safety Tests ===\n');

// -- SYNTAX --
console.log('--- Syntax ---');
try {
  execSync('node --check "' + file + '"', { stdio: 'pipe' });
  check('JavaScript syntax valid', true, '');
} catch(e) {
  check('JavaScript syntax valid', false, 'Syntax error: ' + e.stderr.toString().split('\n')[0]);
}

// -- BANNER --
console.log('\n--- Banner / Flagging ---');
check('Separate if for banner (not comma operator)',
  has('if(o&&("high"===o.level||"medium"===o.level))'),
  'Banner call l(t,o) must be in its own if() - comma operator bug crashes forEach silently.');
check('Old comma operator GONE',
  !has('if(!o||"high"!==o.level&&"medium"!==o.level||l(t,o),'),
  'Remove the comma operator if() pattern completely.');
check('Safe chrome.runtime.getURL',
  has('try{i=chrome.runtime.getURL'),
  'Wrap getURL in try/catch: try{i=chrome.runtime.getURL("logo.png")}catch(_e){i=""}');
check('Banner error caught',
  has('[gscam] banner error'),
  'Add try/catch around l(t,o) call.');

// -- INIT --
console.log('\n--- Initialisation ---');
check('readyState timing fix',
  has('document.readyState==="complete"'),
  'Use readyState check so init runs even if load event already fired.');
check('var _gscamInit (not named fn expression)',
  has('var _gscamInit=function()'),
  'Named fn expressions are not in outer scope. Use: var _gscamInit=function(){...}');
check('Debounce 600ms (not 250ms)',
  has('return f(t)}),600)') && !has('return f(t)}),250)'),
  'Increase debounce from 250 to 600ms.');

// -- EMAIL ALERTS --
console.log('\n--- Email Alerts ---');
check('Correct server URL (scam-alarm-server-SEVEN)',
  has('scam-alarm-server-seven.vercel.app/api/send-mail'),
  'URL MUST be https://scam-alarm-server-seven.vercel.app/api/send-mail (note: -seven)');
check('Wrong URL absent (without -seven)',
  !has('scam-alarm-server.vercel.app/api/send-mail') ||
   has('scam-alarm-server-seven.vercel.app/api/send-mail'),
  'scam-alarm-server.vercel.app (without -seven) returns 404. Always use -seven.');
check('rt(s).catch() - async error handling',
  has('rt(s).catch(') && !has('try{rt(s)}'),
  'Replace try{rt(s)}catch() with rt(s).catch(fn) - try/catch cannot catch async errors.');
check('Semicolon before case 14',
  has('notifyRisk error",t)});case 14:'),
  'Add ; after rt(s).catch(...) before case 14: - missing semicolon = SyntaxError.');
check('parent_email guard',
  has('e&&e.message_id&&e.parent_email'),
  'Skip alert when parent_email is null: if(e&&e.message_id&&e.parent_email)');
check('sentMessageIds capped at 200',
  has('.slice(-200)'),
  'Add .slice(-200) when saving sentMessageIds.');
check('logEvent wrapped in try/catch',
  has('[gscam] logEvent error'),
  'Wrap v.apply() in try/catch to isolate logEvent errors from banner.');

// -- KEYWORDS --
console.log('\n--- Keyword Categories (upgraded scan rules) ---');
var cats = [
  'financial_high_risk','urgency_tactics','relationship_manipulation',
  'location_red_flags','payment_request_tactics','fake_invoice_scam',
  'account_threat_scam','credential_phishing','gift_card_scam',
  'impersonation_scam','crypto_investment_scam','sextortion_scam',
  'fake_job_scam','gambling_spam','health_scam','fake_software'
];
cats.forEach(function(cat) {
  check('Category present: ' + cat, has(cat),
    cat + ' missing - ensure keywords from content_v15_final.js are included.');
});

// -- SUMMARY --
console.log('\n=== Results ===');
console.log('  Passed: ' + passed + '  |  Failed: ' + failed);
console.log();
if (failed === 0) {
  console.log('✅  ALL ' + passed + ' TESTS PASSED - safe to install');
  process.exit(0);
} else {
  console.log('❌  ' + failed + ' TESTS FAILED - DO NOT INSTALL');
  console.log('   Paste this output into Claude and it will fix the issues.');
  process.exit(1);
}
