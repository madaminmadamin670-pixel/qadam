// Makes the two web pages Google Play asks for: the privacy policy and the account deletion page.
// The text of the policy comes from the app and the addresses from gradle.properties, so nothing is written twice.
//
//   node play/site/build.mjs      then publish the folder play/site/dist
import { cpSync, mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const here = dirname(fileURLToPath(import.meta.url))
const root = join(here, '../..')
const dist = join(here, 'dist')
const res = join(root, 'app/src/main/res')

const settings = Object.fromEntries(
  readFileSync(join(root, 'gradle.properties'), 'utf8')
    .split('\n')
    .filter((line) => line.trim() && !line.trim().startsWith('#'))
    .map((line) => [line.slice(0, line.indexOf('=')).trim(), line.slice(line.indexOf('=') + 1).trim()]),
)
const contact = settings['qadam.support.email']
const projectId = settings['qadam.firebase.projectId']
const googleClientId = settings['qadam.google.webClientId']
const apiKey = settings['qadam.firebase.webApiKey'] || settings['qadam.firebase.apiKey']
const online = Boolean(settings['qadam.firebase.apiKey'] && projectId)
if (!contact) {
  console.error('gradle.properties faylida qadam.support.email bo\'sh. Avval email manzilni yozing.')
  process.exit(1)
}

const escape = (text) => text.replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' })[c])
const mail = `<a href="mailto:${escape(contact)}">${escape(contact)}</a>`

const languages = [
  { id: 'uz', name: 'Oʻzbekcha', folder: 'uz', or: 'yoki' },
  { id: 'uz-Cyrl', name: 'Ўзбекча', folder: 'b+uz+Cyrl', or: 'ёки' },
  { id: 'ru', name: 'Русский', folder: 'ru', or: 'или' },
  { id: 'en', name: 'English', folder: '', or: 'or' },
]

// Ilovada har telefon o'zinikini ko'rsatadi, sahifa esa Android va iPhone uchun bitta.
function policy({ folder, or }) {
  const place = (kind) => join(res, folder ? `${kind}-${folder}` : kind)
  const strings = readFileSync(join(place('values'), 'strings.xml'), 'utf8')
  const backup = ['backup_android', 'backup_iphone'].map((name) => strings.match(new RegExp(`name="${name}">([^<]*)<`))[1]).join('; ')
  return readFileSync(join(place('raw'), online ? 'privacy_cloud.txt' : 'privacy_phone.txt'), 'utf8')
    .replace('{backup}', backup)
    .replace('{store}', `Google Play ${or} App Store`)
    .trim()
    .split(/\n\s*\n/)
    .map((part) => (part.startsWith('# ') ? `<h2>${escape(part.slice(2))}</h2>` : `<p>${escape(part).replace('{contact}', mail)}</p>`))
    .join('\n')
}

const words = JSON.parse(readFileSync(join(here, 'words.json'), 'utf8'))

function page(title, sections, extra = '') {
  return `<!doctype html>
<html lang="uz">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${escape(title)}</title>
<link rel="icon" href="icon.png">
<link rel="stylesheet" href="style.css">
</head>
<body>
<header><p class="brand"><img src="icon.png" alt="" width="40" height="40">Qadam</p>
<nav>${languages.map((l) => `<a href="#${l.id}" hreflang="${l.id}" lang="${l.id}">${l.name}</a>`).join('')}</nav></header>
<main>
${sections}
</main>
${extra}<script src="page.js"></script>
</body>
</html>
`
}

const section = (id, body) => `<section id="${id}" lang="${id}">\n${body}\n</section>`

const privacy = page(
  'Qadam: maxfiylik siyosati, политика конфиденциальности, privacy policy',
  languages.map((l) => section(l.id, `<h1>${escape(words[l.id].policy)}</h1>\n${policy(l)}`)).join('\n'),
)

function deletion(l) {
  const t = words[l.id]
  const steps = `<ol>${t.steps.map((step) => `<li>${escape(step)}</li>`).join('')}</ol>`
  if (!online) return `<h1>${escape(t.title)}</h1>\n<p>${escape(t.phoneOnly)}</p>\n<h2>${escape(t.inApp)}</h2>\n${steps}\n<p>${escape(t.questions)} ${mail}</p>`
  return `<h1>${escape(t.title)}</h1>
<p>${escape(t.what)}</p>
<h2>${escape(t.here)}</h2>
<form>
<label>${escape(t.email)}<input name="email" type="email" autocomplete="username" required></label>
<label>${escape(t.password)}<input name="password" type="password" autocomplete="current-password" required></label>
<p class="problem" role="alert" hidden></p>
<button>${escape(t.button)}</button>
</form>
${googleClientId ? `<p>${escape(t.google)}</p>\n<div class="google"></div>` : ''}
<h2>${escape(t.inApp)}</h2>
${steps}
<p>${escape(t.questions)} ${mail}</p>`
}

const settingsForPage = JSON.stringify({ apiKey, projectId, googleClientId, words }).replace(/</g, '\\u003c')
const removal = page(
  'Qadam: hisobni oʻchirish, удаление аккаунта, delete the account',
  languages.map((l) => section(l.id, deletion(l))).join('\n'),
  online
    ? `<script type="application/json" id="settings">${settingsForPage}</script>\n<script src="delete.js"></script>\n${googleClientId ? '<script src="https://accounts.google.com/gsi/client" async onload="showGoogle()"></script>\n' : ''}`
    : '',
)

rmSync(dist, { recursive: true, force: true })
mkdirSync(dist, { recursive: true })
writeFileSync(join(dist, 'index.html'), privacy)
writeFileSync(join(dist, 'delete.html'), removal)
for (const file of ['style.css', 'page.js', ...(online ? ['delete.js'] : [])]) cpSync(join(here, file), join(dist, file))
cpSync(join(here, '../graphics/icon-512.png'), join(dist, 'icon.png'))
cpSync(join(res, 'font/fira_extrabold.ttf'), join(dist, 'fira.ttf'))
cpSync(join(res, 'font/onest.ttf'), join(dist, 'onest.ttf'))
console.log(`Tayyor: ${dist}\n  index.html  - maxfiylik siyosati (${online ? 'bulut' : 'faqat telefon'} varianti)\n  delete.html - hisobni o'chirish`)
