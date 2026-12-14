import { Invites, Users } from "@/components/AdminPanels";
import { PageHeader } from "@/components/ui";
import { initials } from "@/core/icons";
import { getDb } from "@/server/db";
import { listInvites } from "@/server/invites";
import { requireAdmin } from "@/server/session";
import { listUsers } from "@/server/users";

export const metadata = { title: "Admin · Kharcha Paani" };

const day = (d: Date) => new Intl.DateTimeFormat("en-GB", { day: "numeric", month: "short", year: "numeric", timeZone: "UTC" }).format(d);

/** Admins only (anyone else gets a 404): who has an account, and invite links. */
export default async function AdminPage() {
  const me = await requireAdmin();
  const db = await getDb();
  const [users, invites] = await Promise.all([listUsers(db), listInvites(db)]);
  return (
    <>
      <PageHeader title="Users and invites" back={{ href: "/settings", label: "Settings", inRail: true }} sub={`${users.length} ${users.length === 1 ? "user" : "users"} on this site`} />
      <div className="grid grid-cols-1 items-start gap-x-6 gap-y-4 xl:grid-cols-12">
        <div className="xl:col-span-7">
          <Users users={users.map((u) => ({
            id: u.id, name: u.name, email: u.email, role: u.role, joined: day(u.joined), lastImport: u.lastImport ? day(u.lastImport) : null,
            transactions: u.transactions, rows: u.rows, you: u.id === me.id, avatar: initials(u.name || u.email),
          }))} />
        </div>
        <div className="xl:col-span-5">
          <Invites invites={invites.map((i) => ({
            id: i.id, note: i.note, created: day(i.createdAt), expires: day(i.expiresAt), status: i.status, usedBy: i.usedBy,
          }))} />
        </div>
      </div>
    </>
  );
}
