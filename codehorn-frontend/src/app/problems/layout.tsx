import { PropsWithChildren } from "react";
import SiteShell from "../components/SiteShell";

export default function ProblemsLayout({ children }: PropsWithChildren) {
  return <SiteShell>{children}</SiteShell>;
}
