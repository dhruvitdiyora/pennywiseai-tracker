import { Loading } from "@/components/states";

export default function PageLoading() {
  return <Loading title="Settings" back={{ href: "/", label: "Home", inRail: true }} />;
}
