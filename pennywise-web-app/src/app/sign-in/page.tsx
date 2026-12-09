import { redirect } from "next/navigation";
import { AuthForm } from "@/components/AuthForm";
import { hasUsers } from "@/server/auth";
import { getDb } from "@/server/db";

export default async function Page() {
  if (!(await hasUsers(await getDb()))) redirect("/setup");
  return <AuthForm mode="sign-in" />;
}
