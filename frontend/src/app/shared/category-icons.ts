/** Icons for the seeded categories, keyed by their stored (English) name. */
const CATEGORY_ICONS: Record<string, string> = {
  'Electronics': '💻',
  'Home & Living': '🏠',
  'Fashion': '👕',
  'Vehicles': '🚗',
  'Sports & Outdoors': '⚽',
  'Laptops': '💻',
  'Desktops': '🖥️',
  'Gaming Consoles': '🎮',
  'Phones': '📱',
  'Tablets': '📲',
  'Furniture': '🛋️',
  'Appliances': '🧺',
  'Decor': '🖼️',
  'Women': '👗',
  'Men': '👔',
  'Kids': '🧸',
  'Accessories': '👜',
  'Cars': '🚗',
  'Motorcycles': '🏍️',
  'Bicycles': '🚲',
  'Fitness': '🏋️',
  'Camping': '⛺',
  'Cycling': '🚴'
};

export function getCategoryIcon(categoryName: string | null | undefined): string {
  return (categoryName && CATEGORY_ICONS[categoryName]) || '🏷️';
}
