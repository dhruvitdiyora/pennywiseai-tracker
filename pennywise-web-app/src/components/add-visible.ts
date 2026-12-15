/** Scrolls smaller than this don't turn "+" on or off: a resting finger jitters. */
const STEP = 4;

/**
 * Whether the phone's "+" shows (FabVisibility.kt): at the top, after any scroll up, and at the
 * end. It hides only while the page is scrolled down, so adding never needs the end of a list.
 * [from] is where the last answer, [shown], was given; carry both into the next call.
 */
export function addVisible(y: number, end: number, from: number, shown: boolean): { from: number; shown: boolean } {
  // Past either end too: iOS lets a page bounce.
  if (y <= STEP || y >= end - 12) return { from: y, shown: true };
  if (Math.abs(y - from) < STEP) return { from, shown };
  return { from: y, shown: y < from };
}
