// Hall of Fame photos. The Android app stores a device-local content:// URI in
// `imageUri`; the web equivalent keeps a downscaled copy in this browser and
// stores a short `local-img:<id>` reference (rules cap imageUri at 500 chars).
// Plain https:// image links also work and show on every device.

const PREFIX = 'local-img:';
const STORE = 'tcuiar:img:';

export async function saveLocalImage(file: File, maxSide = 900): Promise<string> {
  const bitmap = await createImageBitmap(file);
  const scale = Math.min(1, maxSide / Math.max(bitmap.width, bitmap.height));
  const canvas = document.createElement('canvas');
  canvas.width = Math.round(bitmap.width * scale);
  canvas.height = Math.round(bitmap.height * scale);
  canvas.getContext('2d')!.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
  bitmap.close();
  const dataUrl = canvas.toDataURL('image/jpeg', 0.8);
  const id = crypto.randomUUID().replace(/-/g, '').slice(0, 16);
  try {
    localStorage.setItem(STORE + id, dataUrl);
  } catch {
    throw new Error('Sem espaço no navegador para guardar a foto.');
  }
  return PREFIX + id;
}

export function resolveImage(uri: string | null | undefined): string | null {
  if (!uri) return null;
  if (uri.startsWith(PREFIX)) return localStorage.getItem(STORE + uri.slice(PREFIX.length));
  if (/^https?:\/\//i.test(uri) || uri.startsWith('data:image/')) return uri;
  return null; // e.g. Android content:// URIs aren't reachable from the web
}

export function deleteLocalImage(uri: string | null | undefined): void {
  if (uri?.startsWith(PREFIX)) localStorage.removeItem(STORE + uri.slice(PREFIX.length));
}
