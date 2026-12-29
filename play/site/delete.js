// Deletes an account without the app: first the person's data, then the account itself.
const { apiKey, projectId, googleClientId, words, identityUrl, firestoreUrl } = JSON.parse(document.getElementById('settings').textContent)
const identity = `${identityUrl ?? 'https://identitytoolkit.googleapis.com'}/v1/accounts`
const firestore = `${firestoreUrl ?? 'https://firestore.googleapis.com'}/v1`
const documents = `projects/${projectId}/databases/(default)/documents`

class Refused extends Error {}

async function call(url, body, token) {
  const headers = token ? { Authorization: `Bearer ${token}` } : {}
  if (body) headers['Content-Type'] = 'application/json'
  const reply = await fetch(url, { method: body ? 'POST' : 'GET', headers, body: body && JSON.stringify(body) })
  const json = await reply.json().catch(() => ({}))
  if (!reply.ok) throw new Refused((Array.isArray(json) ? json[0] : json).error?.message ?? reply.status)
  return json
}

const account = (method, body) => call(`${identity}:${method}?key=${encodeURIComponent(apiKey)}`, body)

async function erase({ localId, idToken }) {
  const user = `${documents}/users/${localId}`
  const names = [user]
  let page = ''
  do {
    const found = await call(`${firestore}/${user}/months?pageSize=100&mask.fieldPaths=none${page && `&pageToken=${encodeURIComponent(page)}`}`, null, idToken)
    names.push(...(found.documents ?? []).map((document) => document.name))
    page = found.nextPageToken
  } while (page)
  for (let i = 0; i < names.length; i += 200) {
    await call(`${firestore}/${documents}:commit`, { writes: names.slice(i, i + 200).map((name) => ({ delete: name })) }, idToken)
  }
  await account('delete', { idToken })
}

function explain(error, text) {
  if (!(error instanceof Refused)) return text.offline
  if (/^(INVALID_LOGIN_CREDENTIALS|EMAIL_NOT_FOUND|INVALID_PASSWORD|INVALID_EMAIL|INVALID_IDP_RESPONSE)/.test(error.message)) return text.wrong
  if (/^TOO_MANY_ATTEMPTS/.test(error.message)) return text.wait
  return text.failed
}

/** Runs [signIn], deletes everything and says how it went, in the language of the section. */
async function run(section, signIn) {
  const text = words[section.id]
  const form = section.querySelector('form')
  const problem = form.querySelector('.problem')
  const button = form.querySelector('button')
  problem.hidden = true
  button.disabled = true
  button.textContent = text.busy
  try {
    await erase(await signIn())
    const done = document.createElement('p')
    done.className = 'done'
    done.textContent = text.done
    done.tabIndex = -1
    section.querySelector('.google')?.remove()
    form.replaceWith(done)
    done.focus()
  } catch (error) {
    problem.textContent = explain(error, text)
    problem.hidden = false
    button.disabled = false
    button.textContent = text.button
  }
}

for (const form of document.querySelectorAll('form')) {
  form.addEventListener('submit', (event) => {
    event.preventDefault()
    const { email, password } = Object.fromEntries(new FormData(form))
    if (!confirm(words[form.closest('section').id].sure)) return
    run(form.closest('section'), () => account('signInWithPassword', { email: email.trim().toLowerCase(), password, returnSecureToken: true }))
  })
}

/** Called when Google's sign-in script has loaded. */
function showGoogle() {
  google.accounts.id.initialize({
    client_id: googleClientId,
    callback: ({ credential }) => {
      const section = [...document.querySelectorAll('section[lang]')].find((one) => !one.hidden)
      if (!confirm(words[section.id].sure)) return
      run(section, () =>
        account('signInWithIdp', {
          postBody: `id_token=${encodeURIComponent(credential)}&providerId=google.com`,
          requestUri: location.origin,
          returnSecureToken: true,
        }))
    },
  })
  for (const place of document.querySelectorAll('.google')) google.accounts.id.renderButton(place, { theme: 'outline', size: 'large' })
}
