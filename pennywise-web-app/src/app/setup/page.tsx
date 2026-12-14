import { redirect } from "next/navigation";
import { AuthForm } from "@/components/AuthForm";
import { hasUsers } from "@/server/auth";
import { getDb } from "@/server/db";

export const metadata = { title: "Set up · Kharcha Paani" };

export default async function Page() {
  if (await hasUsers(await getDb())) redirect("/sign-in");
  return <AuthForm mode="setup" />;
}
