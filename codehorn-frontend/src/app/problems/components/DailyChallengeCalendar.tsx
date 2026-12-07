"use client";

import { getDailyCalendar, getTodaysChallenge } from "@/src/actions/daily-challenge";
import { CalendarDay } from "@/src/types/Dashboard";
import { useQuery } from "@tanstack/react-query";
import { Calendar, ChevronLeft, ChevronRight, Trophy } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";

export const DailyChallengeCalendar = () => {
  const router = useRouter();

  const today = new Date();

  const [calendarDate, setCalendarDate] = useState(today);
  const [selectedDayObj, setSelectedDayObj] = useState(today);

  const currentYear = calendarDate.getFullYear();
  const currentMonth = calendarDate.getMonth();
  const monthKey = `${currentYear}-${String(currentMonth + 1).padStart(2, "0")}`;

  const { data: calendar } = useQuery({
    queryKey: ["daily-calendar", monthKey],
    queryFn: () => getDailyCalendar(monthKey),
  });
  const { data: todays } = useQuery({
    queryKey: ["daily-today"],
    queryFn: () => getTodaysChallenge(),
  });
  const daysByDate = new Map<string, CalendarDay>(
    (calendar?.days ?? []).map((d) => [d.date, d]),
  );
  const keyOf = (d: Date) =>
    `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;

  const handlePrevMonth = () => {
    setCalendarDate(new Date(currentYear, currentMonth - 1, 1));
  };

  const handleNextMonth = () => {
    setCalendarDate(new Date(currentYear, currentMonth + 1, 1));
  };

  const handleTodayMonth = () => {
    const d = new Date();
    setCalendarDate(d);
    setSelectedDayObj(d);
  };

  // Grid calculations
  const firstDayIndex = new Date(currentYear, currentMonth, 1).getDay();
  const totalDaysInMonth = new Date(currentYear, currentMonth + 1, 0).getDate();

  const prevMonthTotalDays = new Date(currentYear, currentMonth, 0).getDate();
  const prevDays = Array.from({ length: firstDayIndex }, (_, i) => {
    const d = prevMonthTotalDays - firstDayIndex + 1 + i;
    return {
      day: d,
      isCurrentMonth: false,
      date: new Date(currentYear, currentMonth - 1, d),
    };
  });

  const currentDays = Array.from({ length: totalDaysInMonth }, (_, i) => {
    const d = i + 1;
    return {
      day: d,
      isCurrentMonth: true,
      date: new Date(currentYear, currentMonth, d),
    };
  });

  const totalCells = prevDays.length + currentDays.length;
  const remainingCells = totalCells % 7 === 0 ? 0 : 7 - (totalCells % 7);
  const nextDays = Array.from({ length: remainingCells }, (_, i) => {
    const d = i + 1;
    return {
      day: d,
      isCurrentMonth: false,
      date: new Date(currentYear, currentMonth + 1, d),
    };
  });

  const allCalendarDays = [...prevDays, ...currentDays, ...nextDays];

  // Map to deterministic problem ID
  const getDailyChallengeForDate = (date: Date) =>
    daysByDate.get(keyOf(date)) ?? null;

  const handleDayClick = (dayDate: Date) => {
    const targetProblem = getDailyChallengeForDate(dayDate);
    if (targetProblem) {
      router.push(
        `/problems/${targetProblem.problemSlug}?daily=${targetProblem.date}`,
      );
    }
  };

  const getDayStatus: (
    day: Date,
  ) => "Completed" | "Partial" | "Attempted" | "Todo" = (day: Date) =>
    getDailyChallengeForDate(day)?.completed ? "Completed" : "Todo";

  return (
    <div className="surface p-4 lg:p-5 mb-5">
      <div className="flex items-center space-x-2.5 mb-5 border-b border-zinc-800/65 pb-3 font-sans">
        <span className="inline-flex w-8 h-8 rounded-lg bg-brand text-brand-ink items-center justify-center"><Trophy className="w-4 h-4" /></span>
        <div>
          <h2 className="text-sm lg:text-base font-extrabold tracking-tight text-zinc-100 font-sans">
            Daily Challenge Hub
          </h2>
          <p className="text-[10px] text-zinc-500 uppercase tracking-widest font-semibold mt-0.5 font-sans">
            Solve a challenge every day to build consistency & track history
          </p>
        </div>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-5 gap-5 items-stretch">
        {/* Calendar Grid Section: spans 3 columns on desktops */}
        <div className="lg:col-span-3 flex flex-col justify-between">
          <div>
            {/* Calendar header controls */}
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 mb-4">
              <span className="text-xs font-bold text-zinc-350 flex items-center space-x-1.5 bg-zinc-950 px-2.5 py-1 rounded-md border border-zinc-850 self-start select-none font-sans">
                <Calendar className="w-3.5 h-3.5 text-amber-400" />
                <span>
                  Selected:{" "}
                  {selectedDayObj.toLocaleDateString("en-US", {
                    month: "short",
                    day: "numeric",
                    year: "numeric",
                  })}
                </span>
              </span>

              <div className="flex items-center bg-zinc-950 border border-zinc-850 rounded-lg p-0.5 space-x-1 select-none">
                <button
                  onClick={handlePrevMonth}
                  className="p-1 hover:bg-zinc-900 text-zinc-400 hover:text-zinc-200 rounded transition cursor-pointer"
                  title="Previous Month"
                >
                  <ChevronLeft className="w-4 h-4" />
                </button>
                <span className="text-xs font-mono font-bold text-zinc-300 px-2 min-w-28 text-center select-none">
                  {MONTH_NAMES[currentMonth]} {currentYear}
                </span>
                <button
                  onClick={handleNextMonth}
                  className="p-1 hover:bg-zinc-900 text-zinc-400 hover:text-zinc-200 rounded transition cursor-pointer"
                  title="Next Month"
                >
                  <ChevronRight className="w-4 h-4" />
                </button>
                <button
                  onClick={handleTodayMonth}
                  className="text-[10px] px-2 py-1 hover:bg-zinc-900 text-amber-500 font-bold rounded transition tracking-tight cursor-pointer font-sans"
                  title="Jump to Today"
                >
                  Today
                </button>
              </div>
            </div>

            {/* Day of week labels */}
            <div className="grid grid-cols-7 gap-1 text-center text-[10px] font-bold text-zinc-500 uppercase select-none tracking-widest border-b border-zinc-850 pb-1.5 mb-2 font-sans">
              {WEEKDAYS.map((w) => (
                <span key={w}>{w}</span>
              ))}
            </div>

            {/* Days grid */}
            <div className="grid grid-cols-7 gap-1.5">
              {allCalendarDays.map((day, idx) => {
                const isSelected =
                  selectedDayObj.getDate() === day.day &&
                  selectedDayObj.getMonth() === day.date.getMonth() &&
                  selectedDayObj.getFullYear() === day.date.getFullYear();
                const isToday =
                  today.getDate() === day.day &&
                  today.getMonth() === day.date.getMonth() &&
                  today.getFullYear() === day.date.getFullYear();
                const status = day.isCurrentMonth
                  ? getDayStatus(day.date)
                  : "Todo";

                // Base classes
                let cellClasses =
                  "h-14 rounded-lg flex flex-col items-center justify-between p-1.5 relative text-xs font-semibold select-none transition-all duration-150 border ";

                if (!day.isCurrentMonth) {
                  cellClasses +=
                    "text-zinc-700 bg-zinc-950/20 opacity-30 cursor-not-allowed border-transparent";
                } else {
                  cellClasses += "cursor-pointer ";

                  if (isSelected) {
                    cellClasses +=
                      "ring-2 ring-brand border-brand scale-[1.04] z-10 ";
                  } else if (isToday) {
                    cellClasses +=
                      "ring-1 ring-zinc-500/50 border-zinc-500/80 ";
                  }

                  switch (status) {
                    case "Completed":
                      cellClasses +=
                        "bg-brand border-brand text-brand-ink font-extrabold hover:brightness-105";
                      break;
                    case "Partial":
                      cellClasses +=
                        "bg-amber-500/10 border-amber-500/30 text-amber-400 hover:bg-amber-500/20";
                      break;
                    case "Attempted":
                      cellClasses +=
                        "bg-rose-500/10 border-rose-500/30 text-rose-400 hover:bg-rose-500/20";
                      break;
                    default:
                      cellClasses += isSelected
                        ? "bg-zinc-850 border-zinc-750 text-zinc-100"
                        : "bg-zinc-905/60 border-zinc-850/40 text-zinc-400 hover:bg-zinc-800/60 hover:text-zinc-200";
                  }
                }

                return (
                  <div
                    key={idx}
                    onClick={() =>
                      day.isCurrentMonth && setSelectedDayObj(day.date)
                    }
                    onDoubleClick={() =>
                      day.isCurrentMonth && handleDayClick(day.date)
                    }
                    className={cellClasses}
                    title={
                      day.isCurrentMonth
                        ? `Challenge for ${day.date.toLocaleDateString()}: ${getDailyChallengeForDate(day.date)?.problemSlug || "none"} (${status})`
                        : ""
                    }
                  >
                    {/* Day number */}
                    <span className="self-start text-[11px] leading-none">
                      {day.day}
                    </span>

                    {/* Status Dot / Indicator */}
                    {day.isCurrentMonth && (
                      <div className="flex items-center space-x-1 mt-1 justify-center w-full">
                        {status === "Completed" && (
                          <span className="w-1.5 h-1.5 rounded-full bg-brand-ink" />
                        )}
                        {status === "Partial" && (
                          <span className="w-1.5 h-1.5 rounded-full bg-amber-500 shadow-[0_0_6px_rgba(245,158,11,0.5)]" />
                        )}
                        {status === "Attempted" && (
                          <span className="w-1.5 h-1.5 rounded-full bg-rose-500 shadow-[0_0_6px_rgba(239,68,68,0.5)]" />
                        )}
                      </div>
                    )}
                  </div>
                );
              })}
            </div>
          </div>

          {/* Minor Legend labels */}
          <div className="flex flex-wrap items-center gap-x-4 gap-y-1.5 pt-3 mt-4 border-t border-zinc-850 text-[10px] font-bold text-zinc-500 uppercase select-none tracking-wider font-sans">
            <span className="flex items-center space-x-1.5">
              <span className="w-2.5 h-2.5 rounded bg-brand border border-brand inline-block" />
              <span>Completed (Solved)</span>
            </span>
            <span className="flex items-center space-x-1.5">
              <span className="w-2.5 h-2.5 rounded bg-amber-500/15 border border-amber-500/30 inline-block" />
              <span>Partial</span>
            </span>
            <span className="flex items-center space-x-1.5">
              <span className="w-2.5 h-2.5 rounded bg-rose-500/15 border border-rose-500/30 inline-block" />
              <span>Attempted</span>
            </span>
            <span className="flex items-center space-x-1.5">
              <span className="w-2.5 h-2.5 rounded bg-zinc-900 border border-zinc-800 inline-block" />
              <span>Todo</span>
            </span>
          </div>
        </div>

        {/* Today's challenge */}
        <div
          className="lg:col-span-2 rounded-xl brand-glow border border-zinc-800 p-5 flex flex-col justify-between gap-6"
          id="daily-today"
        >
          <div className="space-y-2">
            <span className="text-[10px] font-bold uppercase tracking-widest text-accent">
              Today&apos;s challenge
            </span>
            {todays ? (
              <>
                <h3 className="text-2xl font-extrabold tracking-tight capitalize">
                  {todays.problemSlug.replace(/-/g, " ")}
                </h3>
                <p className="text-xs text-zinc-500">
                  {todays.completed
                    ? "Done for today. Come back tomorrow."
                    : "Solve it today to keep your streak alive."}
                </p>
              </>
            ) : (
              <p className="text-sm text-zinc-500">No challenge is scheduled yet.</p>
            )}
          </div>
          {todays && (
            <Link
              href={`/problems/${todays.problemSlug}?daily=${todays.date}`}
              id="daily-today-link"
              className="btn-brand self-start px-4 py-2 rounded-lg text-xs"
            >
              {todays.completed ? "Review it" : "Solve now"}
            </Link>
          )}
        </div>
      </div>
    </div>
  );
};

const MONTH_NAMES = [
  "January",
  "February",
  "March",
  "April",
  "May",
  "June",
  "July",
  "August",
  "September",
  "October",
  "November",
  "December",
];

const WEEKDAYS = ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"];
