import { Loading } from "@/components/states";

export default function PageLoading() {
  return <Loading title="People" back={{ href: "/", label: "Home", inRail: true }} />;
}
