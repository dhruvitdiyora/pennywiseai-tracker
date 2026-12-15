export interface Box { left: number; right: number; top: number; bottom: number }
export interface Placed { left: number; top: number; width: number; maxHeight: number }

/**
 * Where a menu opened from [anchor] goes so that all of it stays in the window: its edge on the
 * anchor's, the left or the right one by the half of the window the anchor is in, pushed back in
 * where that would leave the screen, and above the anchor only when there is more room there than
 * the menu finds below.
 */
export function placeMenu(anchor: Box, menu: { width: number; height: number }, view: { width: number; height: number }, gap = 8, margin = 12): Placed {
  const width = Math.min(menu.width, view.width - 2 * margin);
  const wanted = anchor.left + anchor.right < view.width ? anchor.left : anchor.right - width;
  const left = Math.min(Math.max(wanted, margin), view.width - margin - width);
  const below = view.height - margin - (anchor.bottom + gap);
  const above = anchor.top - gap - margin;
  const up = menu.height > below && above > below;
  const maxHeight = Math.max(0, up ? above : below);
  const height = Math.min(menu.height, maxHeight);
  return { left, top: up ? anchor.top - gap - height : anchor.bottom + gap, width, maxHeight };
}
