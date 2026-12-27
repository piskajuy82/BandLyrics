// Width budgets are in em units so the same wrapper works at both font sizes.
function advance(ch) {
  if (ch === ' ') return 0.34
  if (/[.,:;!'’|ijlI]/.test(ch)) return 0.37
  if (/[ЖШЩЮМФЫжшщюмфWMwm@%]/.test(ch)) return 1.06
  if (/[А-ЯЁA-ZДд]/.test(ch)) return 0.85
  if (/[а-яёa-z0-9]/.test(ch)) return 0.69
  return 1.1
}

export function wrap(text, budget) {
  const rows = []
  let row = ''
  let used = 0
  for (const word of (text || '').trim().split(/\s+/)) {
    if (!word) continue
    let size = 0
    for (const ch of word) size += advance(ch)
    if (row && used + 0.34 + size <= budget) {
      row += ' ' + word
      used += 0.34 + size
      continue
    }
    if (row) rows.push(row)
    row = word
    used = size
    if (size <= budget) continue
    row = ''
    used = 0
    for (const ch of word) {
      const step = advance(ch)
      if (used + step > budget && row) {
        rows.push(row)
        row = ''
        used = 0
      }
      row += ch
      used += step
    }
  }
  if (row) rows.push(row)
  return rows
}
export function layout(text) {
  let rows = wrap(text, 168 / 21)
  const compact = rows.length > 4
  if (compact) rows = wrap(text, 168 / 17)
  const count = Math.max(1, Math.ceil(rows.length / 5))
  const pages = []
  let start = 0
  for (let i = 0; i < count; i++) {
    const end = start + Math.ceil((rows.length - start) / (count - i))
    pages.push(rows.slice(start, end))
    start = end
  }
  return { compact, pages }
}

export function contextRow(text) {
  const value = (text || '').trim()
  let prefix = ''
  let used = 0
  let safe = ''
  for (const ch of value) {
    used += advance(ch)
    if (used > 156 / 14) {
      const space = safe.lastIndexOf(' ')
      return (space > 0 ? safe.slice(0, space) : safe) + '…'
    }
    prefix += ch
    if (used <= 145 / 14) safe = prefix
  }
  return value
}