/** A QR code as one `path` of an `svg`, where each module is one unit. */
export interface QrDrawing {
  readonly viewBox: string;
  readonly path: string;
}

/** The white margin that the standard asks for, in modules. */
const BORDER = 4;

/** The library is loaded only here, the first time that someone opens a code. */
export async function drawQr(content: string): Promise<QrDrawing> {
  const { encodeQR } = await import('qr');
  const rows = encodeQR(content, 'raw', { ecc: 'medium', border: BORDER });
  return {
    viewBox: `0 0 ${rows.length} ${rows.length}`,
    path: rows.map(drawRow).join(''),
  };
}

function drawRow(modules: readonly boolean[], y: number): string {
  return modules.map((dark, x) => (dark ? `M${x} ${y}h1v1h-1z` : '')).join('');
}
