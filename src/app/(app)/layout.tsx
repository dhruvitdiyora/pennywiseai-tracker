import { Nav } from "@/components/Nav";
import { requireOwner } from "@/server/session";

export default async function AppLayout({ children }: { children: React.ReactNode }) {
  await requireOwner();
  return (
    <>
      <Nav />
      <main className="mx-auto max-w-4xl p-4 pb-24 md:ml-52 md:p-8">{children}</main>
    </>
  );
}
