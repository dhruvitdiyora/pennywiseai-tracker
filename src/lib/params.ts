/** A path segment as the user typed it: decoded once, or as is when it isn't valid encoding. */
export function decodeSegment(s: string): string {
  try {
    return decodeURIComponent(s);
  } catch {
    return s;
  }
}
