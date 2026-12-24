"use client";

import { CalendarCheck, Library, Swords } from "lucide-react";
import Link from "next/link";
import { usePathname } from "next/navigation";

const LINKS = [
  { id: "navbar-problems-tab", href: "/problems", label: "Problems", Icon: Library },
  { id: "navbar-contests-tab", href: "/contests", label: "Contests", Icon: Swords },
  { id: "navbar-daily-tab", href: "/daily", label: "Daily", Icon: CalendarCheck },
];

export const NavLinks = () => {
  const path = usePathname();
  return (
    <nav className="flex items-center gap-1 order-last basis-full lg:order-none lg:basis-auto lg:ml-6 lg:mr-auto -mx-1 lg:mx-0 overflow-x-auto">
      {LINKS.map(({ id, href, label, Icon }) => {
        const active = path === href || path.startsWith(`${href}/`);
        return (
          <Link
            key={id}
            id={id}
            href={href}
            aria-current={active ? "page" : undefined}
            className={`relative flex items-center gap-2 px-3 py-1.5 rounded-lg text-xs font-semibold hover:bg-zinc-900 transition-colors ${
              active
                ? "text-zinc-100 after:absolute after:left-3 after:right-3 after:-bottom-[7px] lg:after:-bottom-[13px] after:h-0.5 after:rounded-full after:bg-brand"
                : "text-zinc-400 hover:text-zinc-100"
            }`}
          >
            <Icon className="w-3.5 h-3.5 text-accent" />
            <span>{label}</span>
          </Link>
        );
      })}
    </nav>
  );
};
