import { Categories } from "@/components/Categories";
import { NoData } from "@/components/states";
import { BackLink, PageHeader } from "@/components/ui";
import { getDb } from "@/server/db";
import { loadBase, snapshot } from "@/server/queries/common";
import { requireUser } from "@/server/session";

export const metadata = { title: "Categories · PennyWise" };

export default async function CategoriesPage() {
  const user = await requireUser();
  const db = await getDb();
  const base = await loadBase(db, user.id);
  if (!base) return (<><PageHeader title="Categories" /><NoData /></>);
  const snap = await snapshot(db, base);
  const items = [...snap.categories]
    .sort((a, b) => a.displayOrder - b.displayOrder || a.name.localeCompare(b.name))
    .map((c) => ({
      id: c.sourceId, name: c.name, color: c.color, isIncome: c.isIncome, isSystem: c.isSystem, pending: c.sourceId < 0,
      avatar: snap.styles.category(c.name),
    }));
  return (
    <>
      <BackLink href="/settings">Settings</BackLink>
      <PageHeader title="Categories" sub="Changes reach your phone at its next sync" />
      <Categories items={items} />
    </>
  );
}
