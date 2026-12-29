/* The ring of the app: forty tiles with the middle at (x, y). Shares are parts of the goal; 1 turns it gold. */
function ring(x, y, size, share, yesterday, usual) {
  const count = 40, slope = Math.tan(Math.PI / count), gap = size * .0195;
  const tile = (outer, inner) => [[-1, outer], [1, outer], [1, inner], [-1, inner]].map(([side, r]) => `${side * (r * slope - gap / 2)},${-r}`).join(' ');
  const mark = (at, look) => at == null ? '' : `<circle cy="${-size * .369}" transform="rotate(${360 * at})" ${look}/>`;
  let s = '';
  for (let i = 0; i < count; i++) {
    const lit = Math.min(1, Math.max(0, share * count - i)), color = share >= 1 ? '#ffc93c' : '#5fe0d3';
    const shape = (fill, opacity) => `<polygon points="${tile(size * .497, size * .409)}" transform="rotate(${360 * i / count})" fill="${fill}" stroke="${fill}" stroke-width="${size * .007}" stroke-linejoin="round" opacity="${opacity}"/>`;
    s += shape('#19308f', 1) + (lit ? shape(color, lit) : '');
  }
  s += mark(usual, `r="${size * .0215}" fill="none" stroke="#afc0ff" stroke-width="${size * .009}"`) + mark(yesterday, `r="${size * .0175}" fill="#f8faff"`);
  return `<g transform="translate(${x} ${y})">${s}</g>`;
}
