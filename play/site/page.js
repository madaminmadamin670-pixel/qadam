// Shows one language at a time: the one in the address, or the browser's. Without this script all of them are visible.
const sections = [...document.querySelectorAll('section[lang]')]
function show() {
  const ids = sections.map((section) => section.id)
  const wanted = decodeURIComponent(location.hash.slice(1))
  const id = ids.includes(wanted)
    ? wanted
    : navigator.languages.map((tag) => ids.find((id) => id === tag) ?? ids.find((id) => id === tag.slice(0, 2))).find(Boolean) ?? 'en'
  for (const section of sections) section.hidden = section.id !== id
  for (const link of document.querySelectorAll('nav a')) link.toggleAttribute('aria-current', link.hash === `#${id}`)
  document.documentElement.lang = id
}
addEventListener('hashchange', () => { show(); scrollTo(0, 0) })
show()
