/** When the shown data was backed up: the phone's own clock, so it isn't shifted to another zone. */
export const asOfText = (created: string | null) =>
  `As of ${created
    ? new Intl.DateTimeFormat("en-GB", { dateStyle: "medium", timeStyle: "short", timeZone: "UTC" }).format(new Date(`${created.slice(0, 19)}Z`))
    : "an unknown time"}`;

export function AsOf({ created }: { created: string | null }) {
  return <p className="-mt-4 mb-5 text-sm text-muted">{asOfText(created)}</p>;
}
