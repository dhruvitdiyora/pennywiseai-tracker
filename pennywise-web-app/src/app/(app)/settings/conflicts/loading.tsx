import { Loading } from "@/components/states";

export default function PageLoading() {
  return <Loading title="Conflicts" back={{ href: "/settings", label: "Settings" }} />;
}
