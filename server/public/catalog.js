// Kleiner Artikelkatalog: Vorschläge beim Tippen und passende Symbole für Kacheln.
// Die Android-App nutzt dieselbe Liste (Catalog.kt).
export const CATALOG = [
  ['Äpfel', '🍎'], ['Bananen', '🍌'], ['Birnen', '🍐'], ['Orangen', '🍊'], ['Zitronen', '🍋'], ['Trauben', '🍇'],
  ['Erdbeeren', '🍓'], ['Kirschen', '🍒'], ['Pfirsiche', '🍑'], ['Ananas', '🍍'], ['Melone', '🍉'], ['Kiwi', '🥝'],
  ['Avocado', '🥑'], ['Tomaten', '🍅'], ['Gurke', '🥒'], ['Karotten', '🥕'], ['Kartoffeln', '🥔'], ['Zwiebeln', '🧅'],
  ['Knoblauch', '🧄'], ['Paprika', '🫑'], ['Salat', '🥬'], ['Brokkoli', '🥦'], ['Mais', '🌽'], ['Pilze', '🍄'],
  ['Chili', '🌶️'], ['Ingwer', '🫚'], ['Zucchini', '🥒'], ['Spinat', '🥬'],
  ['Brot', '🍞'], ['Brötchen', '🥖'], ['Baguette', '🥖'], ['Toast', '🍞'], ['Croissants', '🥐'], ['Brezeln', '🥨'],
  ['Milch', '🥛'], ['Butter', '🧈'], ['Käse', '🧀'], ['Joghurt', '🥛'], ['Quark', '🥛'], ['Sahne', '🥛'], ['Eier', '🥚'],
  ['Fleisch', '🥩'], ['Hackfleisch', '🥩'], ['Hähnchen', '🍗'], ['Wurst', '🌭'], ['Schinken', '🥓'], ['Speck', '🥓'],
  ['Fisch', '🐟'], ['Lachs', '🐟'], ['Garnelen', '🦐'], ['Tofu', '🧊'],
  ['Nudeln', '🍝'], ['Reis', '🍚'], ['Mehl', '🌾'], ['Zucker', '🧂'], ['Salz', '🧂'], ['Pfeffer', '🧂'], ['Öl', '🫒'],
  ['Olivenöl', '🫒'], ['Essig', '🍶'], ['Honig', '🍯'], ['Marmelade', '🍓'], ['Müsli', '🥣'], ['Haferflocken', '🥣'],
  ['Cornflakes', '🥣'], ['Ketchup', '🍅'], ['Senf', '🌭'], ['Mayonnaise', '🥚'], ['Pesto', '🌿'], ['Tomatensoße', '🍅'],
  ['Kaffee', '☕'], ['Tee', '🍵'], ['Kakao', '🍫'], ['Schokolade', '🍫'], ['Kekse', '🍪'], ['Chips', '🥔'], ['Nüsse', '🥜'],
  ['Eis', '🍦'], ['Kuchen', '🍰'], ['Pizza', '🍕'], ['Tiefkühlgemüse', '🧊'],
  ['Wasser', '💧'], ['Mineralwasser', '💧'], ['Saft', '🧃'], ['Orangensaft', '🧃'], ['Cola', '🥤'], ['Limonade', '🥤'],
  ['Bier', '🍺'], ['Wein', '🍷'], ['Sekt', '🍾'],
  ['Toilettenpapier', '🧻'], ['Küchenrolle', '🧻'], ['Taschentücher', '🤧'], ['Spülmittel', '🧽'], ['Schwämme', '🧽'],
  ['Waschmittel', '🧺'], ['Müllbeutel', '🗑️'], ['Zahnpasta', '🪥'], ['Zahnbürste', '🪥'], ['Shampoo', '🧴'],
  ['Duschgel', '🧴'], ['Seife', '🧼'], ['Deo', '🧴'], ['Windeln', '👶'], ['Batterien', '🔋'], ['Katzenfutter', '🐈'],
  ['Hundefutter', '🐕'], ['Blumen', '💐'],
].map(([name, emoji]) => ({ name, emoji }));

const norm = (s) => s.toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '');
const INDEX = CATALOG.map((c) => ({ key: norm(c.name), emoji: c.emoji })).sort((a, b) => b.key.length - a.key.length);

export function emojiFor(name) {
  const n = norm(String(name));
  const exact = INDEX.find((c) => c.key === n);
  if (exact) return exact.emoji;
  const partial = INDEX.find((c) => c.key.length >= 3 && (n.includes(c.key) || c.key.includes(n) && n.length >= 4));
  return partial ? partial.emoji : '🛒';
}
