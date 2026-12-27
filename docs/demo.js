const lines = [
  'На табло мерцает время', 'Город прячет шум в карман',
  'На платформе пахнет снегом', 'Свет качнулся у окна',
  'У последнего вагона', 'Нас догоняет тишина'
]
let index = 1
let timer = null
const el = id => document.getElementById(id)
function show(step) {
  index = (index + step + lines.length) % lines.length
  el('prev').textContent = lines[index - 1] || ''
  el('active').textContent = lines[index]
  el('next').textContent = lines[index + 1] || ''
}
function playback(on) {
  clearInterval(timer)
  timer = on ? setInterval(() => show(1), 2400) : null
  el('play').textContent = on ? 'Ⅱ' : '▶'
  el('play').setAttribute('aria-label', on ? 'Приостановить демо' : 'Воспроизвести демо')
}
el('play').onclick = () => playback(!timer)
el('back').onclick = () => show(-1)
el('forward').onclick = () => show(1)
document.addEventListener('visibilitychange', () => { if (document.hidden) playback(false) })
show(0)
if (location.hostname.endsWith('.github.io')) {
  const owner = location.hostname.split('.')[0]
  const repo = location.pathname.split('/')[1]
  for (const link of document.querySelectorAll('[data-file]'))
    link.href = 'https://github.com/' + owner + '/' + repo + '/releases/download/v2.0.5/' + link.dataset.file
}
