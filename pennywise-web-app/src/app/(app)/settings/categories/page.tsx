import { Categories } from "@/components/Categories";
import { NoData } from "@/components/states";
import { PageHeader } from "@/components/ui";
import { getDb } from "@/server/db";
import { loadBase, snapshot } from "@/server/queries/common";
import { requireUser } from "@/server/session";
import { hasPairedDevice } from "@/server/sync/devices";

export const metadata = { title: "Categories · Kharcha Paani" };
const BACK = { href: "/settings", label: "Settings" };

export default async function CategoriesPage() {
  const user = await requireUser();
  const db = await getDb();
  const base = await loadBase(db, user.id);
  if (!base) return (<><PageHeader title="Categories" back={BACK} /><NoData /></>);
  const [snap, syncOn] = await Promise.all([snapshot(db, base), hasPairedDevice(db, user.id)]);
  const items = [...snap.categories]
    .sort((a, b) => a.displayOrder - b.displayOrder || a.name.localeCompare(b.name))
    .map((c) => ({
      id: c.sourceId, name: c.name, color: c.color, isIncome: c.isIncome, isSystem: c.isSystem, pending: syncOn && c.sourceId < 0,
      avatar: snap.styles.category(c.name),
    }));
  return (
    <>
      <PageHeader title="Categories" back={BACK} sub={syncOn ? "Changes reach your phone at its next sync" : undefined} />
      <Categories items={items} />
    </>
  );
}
