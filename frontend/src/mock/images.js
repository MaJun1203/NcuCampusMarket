const tiles = {
  "💻": 0,
  "🎒": 1,
  "⌨️": 2,
  "🏀": 3,
  "🎧": 4,
  "📚": 5,
  "🚲": 6,
  "🎸": 7,
  "📷": 8,
  "🪴": 9,
  "📖": 10,
  "🎨": 11,
  "🎾": 12,
  "🖱️": 13,
  "☕": 14,
  "🎹": 15,
  "📕": 5,
  "🏸": 12,
};
// The existing API separates image URLs with commas. Use blob URLs in the UI
// and stable keys in storage so edited listings survive a page reload.
const urls = new Map();
export function imageUrl(key, photos) {
  if (!key) return "";
  if (urls.has(key)) return urls.get(key);
  if (!key.startsWith("photo:")) {
    const tile = tiles[key];
    if (tile === undefined) return "";
    const url = new URL(`./catalog/${tile}.jpg`, import.meta.url).href;
    urls.set(key, url);
    return url;
  }
  const bytes = atob(photos[key].split(",")[1]);
  const blob = new Blob([Uint8Array.from(bytes, (c) => c.charCodeAt(0))], {
    type: "image/jpeg",
  });
  const url = URL.createObjectURL(blob);
  urls.set(key, url);
  return url;
}

export function imageKeys(images) {
  return images
    .split(",")
    .filter(Boolean)
    .map((url) => [...urls].find(([, v]) => v === url)?.[0])
    .filter(Boolean);
}

export async function compress(file) {
  const img = await createImageBitmap(file);
  const canvas = document.createElement("canvas");
  const scale = Math.min(1, 900 / Math.max(img.width, img.height));
  canvas.width = img.width * scale;
  canvas.height = img.height * scale;
  canvas.getContext("2d").drawImage(img, 0, 0, canvas.width, canvas.height);
  img.close();
  return canvas.toDataURL("image/jpeg", 0.76);
}
