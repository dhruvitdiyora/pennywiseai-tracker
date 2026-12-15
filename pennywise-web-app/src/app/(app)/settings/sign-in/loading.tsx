import { Loading } from "@/components/states";

export default function PageLoading() {
  return <Loading title="Sign-in methods" back={{ href: "/settings", label: "Settings" }} />;
}
