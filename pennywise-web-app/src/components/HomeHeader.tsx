"use client";

import Link from "next/link";
import { useSyncExternalStore } from "react";
import type { Avatar as AvatarData } from "@/core/icons";
import { Avatar } from "./Avatar";
import { greeting } from "./format";
import { Icon } from "./icons";
import { MoreMenu, type Place } from "./MoreMenu";
import { HideAmounts } from "./Nav";
import { PageBar } from "./PageBar";
import { roundClass } from "./ui";

const never = () => () => {};

const PLACES: Place[] = [
  { href: "/settings", title: "Settings", sub: "Your account, phones, import and sign out", icon: "settings", hue: "grey" },
  { href: "/people", title: "People", sub: "Who owes whom, and split groups", icon: "people", hue: "teal" },
  { href: "/analytics?period=last", title: "Last cycle", sub: "Where it went", icon: "chart", hue: "blue" },
  { href: "/settings/categories", title: "Categories", sub: "Names, colours and kinds", icon: "grid", hue: "purple" },
  { href: "/transactions/trash", title: "Trash", sub: "Restore what was deleted", icon: "trash", hue: "red" },
];
const ADMIN: Place = { href: "/admin", title: "Users and invites", sub: "Who can use this site", icon: "shield", hue: "orange" };

/** Home's top: the cover picture under the status bar with the person's greeting on it, and the bar it collapses into. */
export function HomeHeader({ name, avatar, hidden, admin, children }: { name: string; avatar: AvatarData; hidden: boolean; admin: boolean; children?: React.ReactNode }) {
  const hello = useSyncExternalStore(never, () => greeting(new Date().getHours()), () => "Welcome");
  const places = admin ? [...PLACES, ADMIN] : PLACES;
  const me = (size: number) => (
    <Link href="/settings" aria-label="Your account and settings" title="Settings" className="press grid size-12 shrink-0 place-items-center rounded-full"><Avatar avatar={avatar} size={size} round /></Link>
  );
  const plain = "tap grid size-11 shrink-0 place-items-center rounded-full";
  return (
    <>
      <PageBar title="Kharcha Paani" start={70} overlay>
        {me(44)}
        <Link href="/transactions/new" aria-label="Add transaction" title="Add transaction" className={`${roundClass} ml-auto lg:hidden`}><Icon name="plus" className="size-6" /></Link>
        <span className="lg:ml-auto"><MoreMenu places={places} /></span>
      </PageBar>
      <div aria-hidden="true" className="cover">
        {/* eslint-disable-next-line @next/next/no-img-element -- the app's own picture, already in the two sizes it needs */}
        <img src="/pwa/cover-1600.webp" srcSet="/pwa/cover-900.webp 900w, /pwa/cover-1600.webp 1600w" sizes="(min-width: 640px) 100vw, 450px" alt="" fetchPriority="high" />
      </div>
      <div aria-hidden="true" className="cover-top" />
      <header className="flex items-center gap-3 pt-[calc(var(--safe-top)+1.75rem)] pb-5 pl-2">
        {me(48)}
        <div className="min-w-0 flex-1">
          <h1 className="truncate text-lg leading-7 font-bold min-[360px]:text-[22px]"><span className="sr-only">Home, </span>{name}</h1>
          <p className="truncate text-sm text-muted">{hello}</p>
        </div>
        <div className="flex shrink-0 items-center">
          <HideAmounts hidden={hidden} className={plain} />
          <Link href="/people" aria-label="People" title="People" className={`${plain} max-[359px]:hidden`}><Icon name="people" className="size-6" /></Link>
          <MoreMenu places={places} className={plain} />
        </div>
      </header>
      {children}
    </>
  );
}
