import type { IconName } from "./icons";

export interface NavItem { href: string; label: string; icon: IconName }

const HOME: NavItem = { href: "/", label: "Home", icon: "home" };
const TRANSACTIONS: NavItem = { href: "/transactions", label: "Transactions", icon: "list" };
const ACCOUNTS: NavItem = { href: "/accounts", label: "Accounts", icon: "bank" };
const PEOPLE: NavItem = { href: "/people", label: "People", icon: "people" };
const ANALYTICS: NavItem = { href: "/analytics", label: "Analytics", icon: "chart" };

/** The phone's dock. People opens from Home; importing a backup and signing out are in Settings. */
export const DOCK: readonly NavItem[] = [HOME, TRANSACTIONS, ACCOUNTS, ANALYTICS];
/** The rail on a wide screen. */
export const RAIL: readonly NavItem[] = [HOME, TRANSACTIONS, ACCOUNTS, PEOPLE, ANALYTICS];

/** Whether [path] is [href] or a page under it. */
export const isCurrent = (path: string, href: string) => (href === "/" ? path === "/" : path === href || path.startsWith(`${href}/`));
