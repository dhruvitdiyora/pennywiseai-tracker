/**
 * When the shown data was backed up: the phone's own clock, so it isn't shifted to another zone.
 * Null for data kept on the site alone: it is from now, and "As of" would only puzzle.
 */
export const asOfText = ({ backupCreated: created, fromElsewhere }: { backupCreated: string | null; fromElsewhere: boolean }) =>
  fromElsewhere ? `As of ${created
    ? new Intl.DateTimeFormat("en-GB", { dateStyle: "medium", timeStyle: "short", timeZone: "UTC" }).format(new Date(`${created.slice(0, 19)}Z`))
    : "an unknown time"}` : null;

/** The parts of a page's subtitle that there are, with dots between. */
export const subline = (...parts: (string | null | undefined | false)[]) => parts.filter(Boolean).join(" · ") || undefined;
