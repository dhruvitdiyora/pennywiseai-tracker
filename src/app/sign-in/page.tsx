import { redirect } from "next/navigation";
import { AuthForm } from "@/components/AuthForm";
import { hasOwner } from "@/server/auth";
import { getDb } from "@/server/db";

export default async function Page() {
  if (!(await hasOwner(await getDb()))) redirect("/setup");
  return <AuthForm mode="sign-in" />;
}
