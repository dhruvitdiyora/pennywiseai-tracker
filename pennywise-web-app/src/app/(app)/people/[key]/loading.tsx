import { Loading } from "@/components/states";

export default function PageLoading() {
  return <Loading title="Person" back={{ href: "/people", label: "People" }} />;
}
