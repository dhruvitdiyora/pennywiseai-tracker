import { Phones } from "@/components/Phones";
import { PageHeader } from "@/components/ui";
import { getDb } from "@/server/db";
import { requireUser } from "@/server/session";
import { listDevices } from "@/server/sync/devices";
import { conflictCount } from "@/server/sync/web";

export const metadata = { title: "Phones · Kharcha Paani" };

export default async function PhonesPage() {
  const user = await requireUser();
  const db = await getDb();
  const [devices, conflicts] = await Promise.all([listDevices(db, user.id), conflictCount(db, user.id)]);
  return (
    <>
      <PageHeader title="Phones" back={{ href: "/settings", label: "Settings" }} />
      <Phones conflicts={conflicts}
        phones={devices.map((d) => ({ id: d.id, name: d.name, paired: d.createdAt.toISOString(), lastSeen: d.lastSeenAt?.toISOString() ?? null, method: d.signInMethod }))} />
    </>
  );
}
