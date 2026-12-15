"use client";

import Link from "next/link";
import { useState } from "react";
import { Icon, type IconName } from "./icons";
import { Sheet } from "./Sheet";
import { type Hue, RowBody, roundClass, rowClass } from "./ui";

export interface Place { href: string; title: string; sub?: string; icon: IconName; hue: Hue; download?: boolean }

/** The round "…" and the sheet of places behind it, as the app's More options. */
export function MoreMenu({ places, className = roundClass }: { places: Place[]; className?: string }) {
  const [open, setOpen] = useState(false);
  return (
    <>
      <button type="button" aria-label="More options" title="More options" aria-haspopup="dialog" onClick={() => setOpen(true)} className={className}><Icon name="more" className="size-6" /></button>
      <Sheet open={open} title="More options" onClose={() => setOpen(false)}>
        <ul className="rows">
          {places.map(({ href, title, sub, icon, hue, download }) => (
            <li key={href}>
              {download ? <a href={href} download onClick={() => setOpen(false)} className={rowClass}><RowBody icon={icon} hue={hue} title={title} sub={sub} end={null} /></a>
                : <Link href={href} className={rowClass}><RowBody icon={icon} hue={hue} title={title} sub={sub} /></Link>}
            </li>
          ))}
        </ul>
      </Sheet>
    </>
  );
}
