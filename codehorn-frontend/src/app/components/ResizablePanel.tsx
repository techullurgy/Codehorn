"use client";

import { ReactNode, useEffect, useRef, useState } from "react";

type ResizablePanelProps = {
  left: ReactNode;
  right: ReactNode;
  direction: "horizontal" | "vertical";
  initialSplit?: number;
  minSize?: number;
  maxSize?: number;
  idPrefix: string;
  /** Below the lg breakpoint the two panels are stacked (left on top, right below) instead of side by side. */
  stackOnMobile?: boolean;
};

export default function ResizablePanel({
  left,
  right,
  direction,
  initialSplit = 45,
  minSize = 25,
  maxSize = 75,
  idPrefix,
  stackOnMobile = false,
}: ResizablePanelProps) {
  const [splitPercentage, setSplitPercentage] = useState(initialSplit);
  const containerRef = useRef<HTMLDivElement>(null);
  const isDragging = useRef(false);

  // The layout is decided by CSS (md breakpoint); this says which way it currently runs, for dragging.
  const effectiveDirection = () =>
    stackOnMobile && !window.matchMedia("(min-width: 1024px)").matches
      ? "vertical"
      : direction;

  const handleMouseDown = (e: React.PointerEvent) => {
    e.preventDefault();
    isDragging.current = true;
    document.body.style.cursor =
      effectiveDirection() === "horizontal" ? "col-resize" : "row-resize";
    document.body.style.userSelect = "none";
  };

  const handleMouseMove = (e: PointerEvent) => {
    if (!isDragging.current || !containerRef.current) return;

    const rect = containerRef.current.getBoundingClientRect();
    let newPercentage = 50;

    if (effectiveDirection() === "horizontal") {
      const clientX = e.clientX;
      const relativeX = clientX - rect.left;
      newPercentage = (relativeX / rect.width) * 100;
    } else {
      const clientY = e.clientY;
      const relativeY = clientY - rect.top;
      newPercentage = (relativeY / rect.height) * 100;
    }

    // Bound within minSize and maxSize
    if (newPercentage < minSize) newPercentage = minSize;
    if (newPercentage > maxSize) newPercentage = maxSize;

    setSplitPercentage(newPercentage);
  };

  const handleMouseUp = () => {
    if (isDragging.current) {
      isDragging.current = false;
      document.body.style.cursor = "";
      document.body.style.userSelect = "";
    }
  };

  useEffect(() => {
    window.addEventListener("pointermove", handleMouseMove);
    window.addEventListener("pointerup", handleMouseUp);

    return () => {
      window.removeEventListener("pointermove", handleMouseMove);
      window.removeEventListener("pointerup", handleMouseUp);
    };
  }, [direction, stackOnMobile, minSize, maxSize]);

  // The split is a CSS variable so the same value serves both layouts; classes pick the axis.
  const horizontal = direction === "horizontal";
  const stacked = horizontal && stackOnMobile;
  const sizeVar = (pct: number) => ({ "--split": `${pct}%` }) as React.CSSProperties;
  const panelSize = !horizontal
    ? "h-[var(--split)] w-full"
    : stacked
      ? "w-full h-[var(--split)] lg:h-full lg:w-[var(--split)]"
      : "h-full w-[var(--split)]";

  return (
    <div
      ref={containerRef}
      id={`${idPrefix}-container`}
      className={`flex h-full w-full overflow-hidden ${
        !horizontal ? "flex-col" : stacked ? "flex-col lg:flex-row" : "flex-row"
      }`}
    >
      {/* Left / Top Panel */}
      <div
        style={sizeVar(splitPercentage)}
        className={`overflow-hidden min-w-0 min-h-0 flex flex-col ${panelSize}`}
      >
        {left}
      </div>

      {/* Resize Handle / Divider Bar */}
      <div
        id={`${idPrefix}-divider`}
        onPointerDown={handleMouseDown}
        className={`group relative flex shrink-0 items-center justify-center touch-none bg-zinc-900 border-zinc-800 hover:bg-amber-500/20 active:bg-amber-500/40 transition-colors duration-150 ${
          !horizontal
            ? "h-1.5 cursor-row-resize w-full border-y border-zinc-950/40"
            : stacked
              ? "h-2 w-full cursor-row-resize border-y border-zinc-950/40 lg:h-full lg:w-1.5 lg:cursor-col-resize lg:border-y-0 lg:border-x"
              : "w-1.5 cursor-col-resize h-full border-x border-zinc-950/40"
        }`}
      >
        {/* Subtle center drag line */}
        <div
          className={`bg-zinc-700 group-hover:bg-amber-500 transition-colors duration-150 rounded-full ${
            !horizontal
              ? "w-8 h-0.5"
              : stacked
                ? "w-8 h-0.5 lg:h-8 lg:w-0.5"
                : "h-8 w-0.5"
          }`}
        />
      </div>

      {/* Right / Bottom Panel */}
      <div
        style={sizeVar(100 - splitPercentage)}
        className={`overflow-hidden min-w-0 min-h-0 flex flex-col ${panelSize}`}
      >
        {right}
      </div>
    </div>
  );
}
