import React, { useEffect, useMemo, useRef, useState } from "react";
import { api } from "./api";
import { createSuggestionOffsetStore } from "./suggestionOffset";
import {
  LayoutDashboard,
  DoorOpen,
  CalendarPlus,
  Users,
  ArrowRight,
  Plus,
  Printer,
  Shuffle,
  Save,
  Undo2,
  Search,
  CheckCircle2,
  AlertCircle,
  ChevronRight,
  Upload,
  Trash2,
  MoveRight,
} from "lucide-react";
const emptyLayout = () => ({
  columns: Array.from({ length: 4 }, () => ({
    benches: Array.from({ length: 5 }, () => ({
      positions: 2,
      singlePositions: 2,
      blocked: [],
    })),
  })),
});
function LayoutEditor({ value, onChange, mode }) {
  const layout = value || emptyLayout();
  const [manualBenches, setManualBenches] = useState(true);
  function update(fn) {
    onChange({
      ...layout,
      columnWise: true,
      columns: layout.columns.map((c, ci) => ({
        ...c,
        benches: c.benches.map((b, bi) =>
          fn(
            {
              ...b,
              blocked: [...(b.blocked || [])],
              singlePositions: b.singlePositions ?? b.positions,
            },
            ci,
            bi,
          ),
        ),
      })),
    });
  }
  const capacity = (mixed) =>
    layout.columns.reduce(
      (sum, c) =>
        sum +
        c.benches.reduce((n, b) => {
          const positions =
            mode === "DEFAULT" && !layout.columnWise
              ? mixed
                ? Math.min(3, b.positions)
                : Math.min(2, b.positions)
              : mixed
                ? b.positions
                : Math.min(b.positions, b.singlePositions ?? b.positions);
          return (
            n +
            Math.max(
              0,
              positions -
                (b.blocked || []).filter((p) => p <= positions).length,
            )
          );
        }, 0),
      0,
    );
  return (
    <div className="layout-editor">
      <div className="layout-controls">
        <label className="bench-mode-toggle">
          <input type="checkbox" checked={manualBenches} onChange={(e) => { setManualBenches(e.target.checked); if (!e.target.checked) onChange({ ...layout, columnWise: true }); }} />
          Configure Benches Manually
        </label>
        <label>
          Columns
          <input
            type="number"
            min="1"
            max="12"
            value={layout.columns.length}
            onChange={(e) => {
              const n = Math.max(1, +e.target.value);
              onChange({
                ...layout,
                columns: Array.from(
                  { length: n },
                  (_, i) =>
                    layout.columns[i] || {
                      benches: Array.from({ length: 5 }, () => ({
                        positions: 2,
                        singlePositions: 2,
                        blocked: [],
                      })),
                    },
                ),
              });
            }}
          />
        </label>
        <label>
          Orientation
          <select
            value={layout.orientation || "COLUMNS"}
            onChange={(e) =>
              onChange({ ...layout, orientation: e.target.value })
            }
          >
            <option value="COLUMNS">Columns left to right</option>
            <option value="ROWS">Rows left to right</option>
          </select>
        </label>
        {mode === "SPECIAL" && (
          <>
            <span className="capacity">
              Single-semester capacity: {capacity(false)}
            </span>
            <span className="capacity">
              Two-semester capacity: {capacity(true)}
            </span>
          </>
        )}
      </div>
      <div className="columns-edit">
        {layout.columns.map((c, ci) => (
          <div className="col-edit" key={ci}>
            <b>Column {ci + 1}</b>
            <label>
              Benches
              <input
                type="number"
                min="1"
                value={c.benches.length}
                onChange={(e) => {
                  const n = Math.max(1, +e.target.value);
                  onChange({
                    ...layout,
                    columns: layout.columns.map((x, i) =>
                      i === ci
                        ? {
                            benches: Array.from(
                              { length: n },
                              (_, j) =>
                                x.benches[j] || {
                                  positions: 2,
                                  singlePositions: 2,
                                  blocked: [],
                                },
                            ),
                          }
                        : x,
                    ),
                  });
                }}
              />
            </label>
            {manualBenches && c.benches.map((b, bi) => (
              <div className="bench-config" key={bi}>
                <span>Bench {bi + 1}</span>
                <label>
                  {mode === "SPECIAL"
                    ? "Mixed maximum positions"
                    : "Configured positions"}
                  <input
                    type="number"
                    min="1"
                    max="6"
                    value={b.positions}
                    onChange={(e) =>
                      update((x, cx, bx) =>
                        cx === ci && bx === bi
                          ? {
                              ...x,
                              positions: Math.max(1, +e.target.value),
                              singlePositions: Math.min(
                                x.singlePositions ?? x.positions,
                                +e.target.value,
                              ),
                              blocked: x.blocked.filter(
                                (p) => p <= +e.target.value,
                              ),
                            }
                          : x,
                      )
                    }
                  />
                </label>
                {mode === "SPECIAL" && (
                  <label>
                    Single-semester positions
                    <input
                      type="number"
                      min="0"
                      max={b.positions}
                      value={b.singlePositions ?? b.positions}
                      onChange={(e) =>
                        update((x, cx, bx) =>
                          cx === ci && bx === bi
                            ? {
                                ...x,
                                singlePositions: Math.min(
                                  x.positions,
                                  Math.max(0, +e.target.value),
                                ),
                              }
                            : x,
                        )
                      }
                    />
                  </label>
                )}
                <div className="block-row">
                  {Array.from({ length: b.positions }, (_, p) => (
                    <label title={`Position ${p + 1} unavailable`} key={p}>
                      <input
                        type="checkbox"
                        checked={(b.blocked || []).includes(p + 1)}
                        onChange={(e) =>
                          update((x, cx, bx) =>
                            cx === ci && bx === bi
                              ? {
                                  ...x,
                                  blocked: e.target.checked
                                    ? [...x.blocked, p + 1]
                                    : x.blocked.filter((q) => q !== p + 1),
                                }
                              : x,
                          )
                        }
                      />
                      {p + 1} blocked
                    </label>
                  ))}
                </div>
              </div>
            ))}
          </div>
        ))}
      </div>
      {!manualBenches && <div className="column-config-list">
        {layout.columns.map((column, ci) => <label key={ci}>Column {ci + 1} students per bench
          <input type="number" min="1" max="6" value={column.benches[0]?.positions || 2}
            onChange={(e) => {
              const positions = Math.max(1, Math.min(6, +e.target.value || 1));
              onChange({ ...layout, columnWise: true, columns: layout.columns.map((c, index) => index !== ci ? c : {
                ...c, benches: c.benches.map((bench) => ({ ...bench, positions, singlePositions: positions }))
              }) });
            }} />
          <small>{column.benches.length} benches · {column.benches.reduce((n, b) => n + Math.max(0, (+column.benches[0]?.positions || 2) - (b.blocked || []).filter((p) => p <= (+column.benches[0]?.positions || 2)).length), 0)} usable seats</small>
        </label>)}
      </div>}
      <small>
        Blocked physical positions are unavailable in either exam mode. Regular
        classrooms use at most 2 configured positions per bench for one semester
        and at most 3 for two semesters; configured capacities stay hard limits.
      </small>
    </div>
  );
}
const sheetKey = (r) => `${r.sourceId}|${r.sheetIndex}`;
const cohortPrefix = (usn) =>
  (usn || "").toUpperCase().replace(/[0-9]+$/i, "") || "Other";
const semestersLabel = (x) =>
  x?.seatingMode === "MIXED"
    ? `${x.semester} + ${x.semesterB}`
    : x?.semester || "";
const displayStudentName = (student) => {
  const value = student?.name ?? student?.studentName ?? student?.fullName;
  return typeof value === "string" && value.trim() ? value.trim() : "Name not available";
};
const SEMESTER_COLOURS = {
  "3rd semester": { bg: "#ffe4e6", border: "#fda4af", text: "#881337" },
  "5th semester": { bg: "#dcfce7", border: "#86efac", text: "#14532d" },
};
function semesterSeatStyle(semester, semesterLabels = []) {
  if (!semester) return undefined;
  const label = semester.trim().toLowerCase();
  const customLabels = [...new Set([...semesterLabels, semester].map((value) => value.trim().toLowerCase()))]
      .filter((value) => !SEMESTER_COLOURS[value])
      .sort(),
    customIndex = customLabels.indexOf(label),
    hue = (customIndex * 137.508) % 360,
    colour = SEMESTER_COLOURS[label] || {
      bg: `hsl(${hue} 55% 94%)`,
      border: `hsl(${hue} 35% 76%)`,
      text: `hsl(${hue} 38% 24%)`,
    };
  return {
    "--semester-seat-bg": colour.bg,
    "--semester-seat-border": colour.border,
    "--semester-seat-text": colour.text,
  };
}
function effectiveLayout(room, mixed) {
  const saved = JSON.parse(room.layoutJson || '{"columns":[]}');
  return {
    ...saved,
    columns: saved.columns.map((c) => ({
      ...c,
      benches: c.benches.map((b) => {
        const positions =
          room.mode === "DEFAULT" && !saved.columnWise
            ? mixed
              ? Math.min(3, b.positions)
              : Math.min(2, b.positions)
            : mixed
              ? b.positions
              : Math.min(b.positions, b.singlePositions ?? b.positions);
        return {
          ...b,
          positions,
          blocked: (b.blocked || []).filter((p) => p <= positions),
        };
      }),
    })),
  };
}
function effectiveCapacity(room, mixed) {
  const mixedLayout = effectiveLayout(room, mixed),
    singleLayout = mixed ? effectiveLayout(room, false) : mixedLayout;
  return mixedLayout.columns.reduce(
    (sum, column, ci) =>
      sum +
      column.benches.reduce((count, bench, bi) => {
        const other = singleLayout.columns[ci]?.benches[bi],
          positions = Math.max(bench.positions, other?.positions || 0),
          blocked = new Set([...(bench.blocked || []), ...(other?.blocked || [])]);
        return count + Array.from({ length: positions }, (_, i) => i + 1).filter((p) => !blocked.has(p)).length;
      }, 0),
    0,
  );
}
function layoutCapacity(layout) {
  return layout.columns.reduce(
    (sum, c) =>
      sum + c.benches.reduce((n, b) => n + b.positions - b.blocked.length, 0),
    0,
  );
}
function App() {
  const [page, setPage] = useState("home"),
    [rooms, setRooms] = useState([]),
    [exams, setExams] = useState([]),
    [active, setActive] = useState(null),
    [assignments, setAssignments] = useState([]),
    [original, setOriginal] = useState([]),
    [preview, setPreview] = useState(null),
    [importSearch, setImportSearch] = useState(""),
    [importMeta, setImportMeta] = useState([]),
    [sheetSemester, setSheetSemester] = useState({}),
    [mixedUploads, setMixedUploads] = useState([
      { semesterGroup: "A", file: null, sourceId: "" },
      { semesterGroup: "B", file: null, sourceId: "" },
    ]),
    [cohortAssignments, setCohortAssignments] = useState({}),
    [query, setQuery] = useState(""),
    [toast, setToast] = useState("");
  const [roomForm, setRoomForm] = useState(null),
    [examForm, setExamForm] = useState({
      name: "",
      semester: "",
      semesterB: "",
      seatingMode: "SINGLE",
      mixPattern: "B_A_B",
      section: "",
      academicYear: "2026–27",
      term: "Odd",
      examDate: "",
      notes: "",
    });
  const [chosen, setChosen] = useState([]),
    [selectedStudent, setSelectedStudent] = useState(""),
    [ranges, setRanges] = useState([]),
    [suggestedOrder, setSuggestedOrder] = useState(null),
    [pageHistory, setPageHistory] = useState([]),
    [highlightedUsn, setHighlightedUsn] = useState("");
  const suggestionOffsetStoreRef = useRef(null);
  if (suggestionOffsetStoreRef.current === null) {
    let storage = null;
    try {
      storage = window.sessionStorage;
    } catch {
      // The in-memory offset store still works if browser storage is unavailable.
    }
    suggestionOffsetStoreRef.current = createSuggestionOffsetStore(storage);
  }
  const suggestionInFlightRef = useRef(false);
  const [suggestionPending, setSuggestionPending] = useState(false);
  function navigate(next) {
    setPageHistory((h) => (page === next ? h : [...h, page]));
    setPage(next);
  }
  function navigateBack() {
    const previous = pageHistory.at(-1) || "home";
    setPageHistory((h) => h.slice(0, -1));
    setPage(previous);
  }
  const refresh = async () => {
    try {
      const [r, e] = await Promise.all([api.rooms(), api.exams()]);
      setRooms(r);
      setExams(e);
    } catch (e) {
      setToast(e.message);
    }
  };
  useEffect(() => {
    refresh();
  }, []);
  useEffect(() => {
    if (toast) {
      const t = setTimeout(() => setToast(""), 4000);
      return () => clearTimeout(t);
    }
  }, [toast]);
  const dirty =
    JSON.stringify(assignments) !== JSON.stringify(original) ||
    (!!active?.saved &&
      active.rangeRulesJson !== active.originalRangeRulesJson);
  const mixedMode = active?.seatingMode === "MIXED";
  const capacity = chosen.reduce((sum, id) => {
    const r = rooms.find((x) => x.id === id);
    try {
      return sum + (r ? effectiveCapacity(r, mixedMode) : 0);
    } catch {
      return sum;
    }
  }, 0);
  const mixedTripleBenchCount = chosen.reduce((sum, id) => {
    const r = rooms.find((x) => x.id === id);
    try {
      return (
        sum +
        (r
          ? effectiveLayout(r, mixedMode).columns.reduce(
              (n, c) =>
                n +
                c.benches.filter(
                  (b) => b.positions === 3 && b.blocked.length === 0,
                ).length,
              0,
            )
          : 0)
      );
    } catch {
      return sum;
    }
  }, 0);
  const specialLimitedBenchCount = chosen.reduce((sum, id) => {
    const r = rooms.find((x) => x.id === id);
    try {
      return (
        sum +
        (r && r.mode === "SPECIAL"
          ? JSON.parse(r.layoutJson).columns.reduce(
              (n, c) =>
                n +
                c.benches.filter((b) => b.positions - b.blocked.length < 3)
                  .length,
              0,
            )
          : 0)
      );
    } catch {
      return sum;
    }
  }, 0);
  async function openExam(x) {
    try {
      const e = await api.exam(x.id);
      setQuery("");
      setHighlightedUsn("");
      setActive(e);
      setAssignments(JSON.parse(e.assignmentsJson || "[]"));
      setOriginal(JSON.parse(e.originalJson || "[]"));
      setChosen(JSON.parse(e.roomIdsJson || "[]"));
      setRanges(JSON.parse(e.rangeRulesJson || "[]"));
      setSuggestedOrder(null);
      navigate("review");
    } catch (z) {
      setToast(z.message);
    }
  }
  async function createExam(e) {
    e.preventDefault();
    if (
      examForm.seatingMode === "MIXED" &&
      examForm.semester.trim().toLowerCase() ===
        examForm.semesterB.trim().toLowerCase()
    ) {
      setToast("Enter two different semester labels.");
      return;
    }
    try {
      const x = await api.create(examForm);
      setActive(x);
      setAssignments([]);
      setOriginal([]);
      setChosen([]);
      setPreview(null);
      setImportMeta([]);
      setCohortAssignments({});
      setSheetSemester({});
      setMixedUploads([
        { semesterGroup: "A", file: null, sourceId: "" },
        { semesterGroup: "B", file: null, sourceId: "" },
      ]);
      navigate("import");
      refresh();
    } catch (z) {
      setToast(z.message);
    }
  }
  async function importFiles(files) {
    if (!files?.length || !active) return;
    try {
      let sources = [],
        rows = [];
      for (const [i, file] of files.entries()) {
        const result = await api.upload(active.id, file);
        const sourceId = `${Date.now()}-${i}`;
        const sheets = result.sheets.map((sheet) => ({
          ...sheet,
          sourceId,
          fileName: file.name,
          file,
        }));
        sources.push(...sheets);
        for (const sheet of sheets)
          rows.push(
            ...sheet.rows.map((row) => ({
              ...row,
              sourceId,
              fileName: file.name,
              semesterGroup: "",
            })),
          );
      }
      setImportMeta(sources);
      setPreview(rows);
      setSheetSemester({});
      const prefixes = [
        ...new Set(
          rows
            .filter((x) => x.status === "VALID")
            .map((x) => cohortPrefix(x.usn)),
        ),
      ].sort();
      setCohortAssignments((old) =>
        Object.fromEntries(
          prefixes.map((prefix) => [prefix, old[prefix] || ""]),
        ),
      );
      setToast(
        `Read ${rows.length} rows from ${sources.length} worksheets. Review their source and semester mapping.`,
      );
    } catch (e) {
      setToast(e.message);
    }
  }
  function applyImportDuplicateChecks(rows) {
    const seen = new Set();
    return rows.map((original) => {
      const row =
        original.status === "DUPLICATE" &&
        original.message.toLowerCase().includes("duplicate")
          ? { ...original, status: "VALID", message: "" }
          : original;
      if (row.status !== "VALID") return row;
      const usn = row.usn.trim().toUpperCase();
      if (seen.has(usn))
        return {
          ...row,
          status: "DUPLICATE",
          message: "Duplicate USN across imported files or sheets",
        };
      seen.add(usn);
      return { ...row, usn };
    });
  }
  async function importMixedFile(slotIndex, file) {
    if (!file || !active) return;
    const slot = mixedUploads[slotIndex],
      sourceId = `mixed-slot-${slotIndex}`;
    setMixedUploads((old) =>
      old.map((x, i) => (i === slotIndex ? { ...x, file, sourceId: "" } : x)),
    );
    setImportMeta((old) => old.filter((x) => x.sourceId !== sourceId));
    setPreview((old) => (old || []).filter((x) => x.sourceId !== sourceId));
    try {
      const result = await api.upload(active.id, file);
      const sources = result.sheets.map((sheet) => ({
        ...sheet,
        sourceId,
        fileName: file.name,
        file,
        semesterGroup: slot.semesterGroup,
      }));
      const added = sources.flatMap((source) =>
        source.rows.map((row) => ({
          ...row,
          sourceId,
          fileName: file.name,
          semesterGroup: slot.semesterGroup,
        })),
      );
      setMixedUploads((old) =>
        old.map((x, i) => (i === slotIndex ? { ...x, file, sourceId } : x)),
      );
      setImportMeta((old) => [
        ...old.filter((x) => x.sourceId !== sourceId),
        ...sources,
      ]);
      setPreview((old) =>
        applyImportDuplicateChecks([...(old || []), ...added]),
      );
      setToast(
        `Loaded ${file.name} for ${slot.semesterGroup === "A" ? active.semester : active.semesterB}; review its rows below.`,
      );
    } catch (e) {
      setMixedUploads((old) =>
        old.map((x, i) =>
          i === slotIndex ? { ...x, file: null, sourceId: "" } : x,
        ),
      );
      setToast(e.message);
    }
  }
  function changeMixedSemester(slotIndex, value) {
    const current = mixedUploads[slotIndex],
      otherIndex = slotIndex === 0 ? 1 : 0,
      other = mixedUploads[otherIndex];
    if (other.file && other.semesterGroup === value) {
      const next = [...mixedUploads];
      next[slotIndex] = { ...current, semesterGroup: value };
      next[otherIndex] = { ...other, semesterGroup: current.semesterGroup };
      setMixedUploads(next);
      setPreview((old) =>
        applyImportDuplicateChecks(
          old.map((row) =>
            row.sourceId === current.sourceId
              ? { ...row, semesterGroup: value }
              : row.sourceId === other.sourceId
                ? { ...row, semesterGroup: current.semesterGroup }
                : row,
          ),
        ),
      );
      setImportMeta((old) =>
        old.map((source) =>
          source.sourceId === current.sourceId
            ? { ...source, semesterGroup: value }
            : source.sourceId === other.sourceId
              ? { ...source, semesterGroup: current.semesterGroup }
              : source,
        ),
      );
      return;
    }
    setMixedUploads((old) =>
      old.map((slot, i) =>
        i === slotIndex ? { ...slot, semesterGroup: value } : slot,
      ),
    );
    if (current.sourceId) {
      setPreview((old) =>
        applyImportDuplicateChecks(
          old.map((row) =>
            row.sourceId === current.sourceId
              ? { ...row, semesterGroup: value }
              : row,
          ),
        ),
      );
      setImportMeta((old) =>
        old.map((source) =>
          source.sourceId === current.sourceId
            ? { ...source, semesterGroup: value }
            : source,
        ),
      );
    }
  }
  async function reloadSheet(source, column, semesterColumn) {
    try {
      const result = await api.upload(
        active.id,
        source.file,
        column,
        false,
        source.sheetIndex,
        semesterColumn,
      );
      const updated = {
        ...result.sheets[0],
        sourceId: source.sourceId,
        fileName: source.fileName,
        file: source.file,
      };
      setImportMeta((old) =>
        old.map((x) =>
          x.sourceId === source.sourceId && x.sheetIndex === source.sheetIndex
            ? updated
            : x,
        ),
      );
      setPreview((old) =>
        [
          ...old.filter(
            (x) =>
              !(
                x.sourceId === source.sourceId &&
                x.sheetIndex === source.sheetIndex
              ),
          ),
          ...updated.rows.map((row) => ({
            ...row,
            sourceId: source.sourceId,
            fileName: source.fileName,
            semesterGroup: source.semesterGroup || "",
          })),
        ].sort((a, b) => a.sourceId.localeCompare(b.sourceId) || a.row - b.row),
      );
    } catch (e) {
      setToast(e.message);
    }
  }
  async function continueStudents() {
    const rows = preview || [];
    if (active.seatingMode === "MIXED") {
      const selected = mixedUploads.map((x) => x.semesterGroup);
      if (
        mixedUploads.some(
          (x) =>
            !x.file ||
            !x.sourceId ||
            !preview.some(
              (r) => r.sourceId === x.sourceId && r.status === "VALID",
            ),
        ) ||
        new Set(selected).size !== 2 ||
        !selected.includes("A") ||
        !selected.includes("B")
      ) {
        setToast(
          "Upload one workbook for each selected semester and assign the two distinct semester labels before continuing.",
        );
        return;
      }
    }
    const valid = rows.filter((r) => r.status === "VALID");
    const seen = new Set();
    for (const r of valid) {
      if (seen.has(r.usn)) {
        r.status = "DUPLICATE";
        r.message = "Duplicate after correction";
      } else seen.add(r.usn);
    }
    setPreview([...rows]);
    const ok = rows.filter((r) => r.status === "VALID").map((r) => r.usn),
      excluded = rows.filter((r) => r.status !== "VALID").map((r) => r.usn),
      groups = {};
    if (active.seatingMode === "MIXED") {
      for (const usn of ok) {
        const row = rows.find((r) => r.usn === usn);
        const raw = (row?.sourceSemester || "").trim().toLowerCase();
        const sourceMatch =
          raw === active.semester.trim().toLowerCase()
            ? "A"
            : raw === active.semesterB.trim().toLowerCase()
              ? "B"
              : "";
        const group =
          active.seatingMode === "MIXED"
            ? row?.semesterGroup || ""
            : row?.semesterGroup ||
              sourceMatch ||
              sheetSemester[sheetKey(row)] ||
              cohortAssignments[cohortPrefix(usn)];
        if (!group) {
          setToast(
            `Assign a semester to ${usn} using its worksheet/file mapping, source semester, or cohort mapping.`,
          );
          return;
        }
        groups[usn] = group === "A" ? active.semester : active.semesterB;
      }
      if (
        !Object.values(groups).includes(active.semester) ||
        !Object.values(groups).includes(active.semesterB)
      ) {
        setToast(
          "Both semesters need at least one eligible student. Confirm the semester mapping for each imported group.",
        );
        return;
      }
    } else for (const usn of ok) groups[usn] = active.semester;
    try {
      const x = await api.students(active.id, ok, excluded, rows, groups);
      setActive(x);
      setSuggestedOrder(null);
      navigate("rooms");
    } catch (e) {
      setToast(e.message);
    }
  }
  async function chooseRooms() {
    try {
      const x = await api.selectRooms(active.id, chosen);
      setActive(x);
      setRanges([]);
      setSuggestedOrder(null);
      navigate("configure");
      setToast("Enter room ranges manually or choose Suggest balanced ranges.");
    } catch (e) {
      setToast(e.message);
    }
  }
  async function useSuggestedRanges() {
    if (suggestionInFlightRef.current) return;
    suggestionInFlightRef.current = true;
    setSuggestionPending(true);
    try {
      const { key, value: shiftOffset } = suggestionOffsetStoreRef.current.read(active);
      const suggestion = await api.suggestRanges(active.id, shiftOffset);
      const nextOffset = Number(suggestion.nextOffset);
      if (!Number.isInteger(nextOffset) || nextOffset < 0)
        throw new Error("The range suggestion response did not include a valid next offset.");
      suggestionOffsetStoreRef.current.write(key, nextOffset);
      setRanges(suggestion.ranges);
      setSuggestedOrder(suggestion.studentOrder || null);
      setToast(suggestion.unassigned
        ? `Only ${suggestion.assigned} of ${JSON.parse(active.studentsJson || "[]").length} eligible students fit; add room capacity before previewing.`
        : suggestion.assigned === 0 && JSON.parse(active.studentsJson || "[]").length > 0
          ? "The selected rooms have no usable seats. Adjust room capacity before suggesting an arrangement."
        : suggestion.shiftStep === 0
          ? "Only one distinct circular arrangement is possible for this student list."
          : `Balanced ranges rotated across selected rooms. Review them before generating.`);
    } catch (e) {
      setToast(e.message);
    } finally {
      suggestionInFlightRef.current = false;
      setSuggestionPending(false);
    }
  }
  async function generate() {
    if (capacity < JSON.parse(active.studentsJson || "[]").length) {
      setToast(
        `Selected rooms have ${capacity} seats for ${JSON.parse(active.studentsJson).length} eligible students. Adjust room selection or layout.`,
      );
      return;
    }
    if (
      active.saved &&
      !window.confirm(
        "Apply these room ranges and replace the saved arrangement? The current saved arrangement remains available until you save the new proposal.",
      )
    )
      return;
    try {
      await api.setRanges(active.id, ranges);
      const r = await api.generate(active.id, !!active.saved, suggestedOrder);
      setAssignments(r.assignments);
      const x = await api.exam(active.id);
      setActive(x);
      setOriginal(JSON.parse(x.originalJson || "[]"));
      navigate("review");
      setToast(
        `${r.assigned} students allocated by room range · ${r.unused} seats empty`,
      );
    } catch (e) {
      setToast(e.message);
    }
  }
  function addRange(roomId) {
    setSuggestedOrder(null);
    setRanges((rs) => [
      ...rs,
      {
        roomId,
        startUsn: "",
        endUsn: "",
        ...(active.seatingMode === "MIXED" ? { semester: active.semester } : {}),
      },
    ]);
  }
  function editRange(index, key, value) {
    setSuggestedOrder(null);
    setRanges((rs) =>
      rs.map((r, i) =>
        i === index
          ? {
              ...r,
              [key]: key === "startUsn" || key === "endUsn" ? value.toUpperCase().trim() : value,
            }
          : r,
      ),
    );
  }
  function removeRange(index) {
    setSuggestedOrder(null);
    setRanges((rs) => rs.filter((_, i) => i !== index));
  }
  async function removeExam(x) {
    if (
      !window.confirm(
        `Delete arrangement “${x.name}” and its imported students and saved seats? This cannot be undone.`,
      )
    )
      return;
    try {
      await api.deleteExam(x.id);
      setExams((items) => items.filter((e) => e.id !== x.id));
      setToast("Arrangement deleted.");
    } catch (e) {
      setToast(e.message);
    }
  }
  async function save() {
    try {
      const x = await api.assign(active.id, assignments);
      await api.save(x.id);
      const persisted = await api.exam(x.id);
      const stored = JSON.parse(persisted.assignmentsJson || "[]");
      setActive(persisted);
      setAssignments(stored);
      setOriginal(stored);
      refresh();
      setToast("Arrangement saved, reloaded from the backend, and validated.");
    } catch (e) {
      setToast(e.message);
    }
  }
  function printArrangement(roomId = null) {
    const roomCards = [...document.querySelectorAll(".review-room")];
    const previousDisplay = roomCards.map((card) => card.style.display);
    const restore = () => {
      roomCards.forEach((card, index) => {
        card.style.display = previousDisplay[index];
      });
      document.body.classList.remove("print-single-room");
    };
    const printedAt = new Intl.DateTimeFormat("en-IN", {
      day: "2-digit",
      month: "short",
      year: "numeric",
      hour: "numeric",
      minute: "2-digit",
      hour12: true,
    }).format(new Date());
    document.querySelectorAll(".print-header-date").forEach((element) => {
      element.textContent = printedAt;
    });
    if (roomId !== null) {
      document.body.classList.add("print-single-room");
      roomCards.forEach((card) => {
        if (card.dataset.roomId !== String(roomId)) card.style.display = "none";
      });
      window.addEventListener("afterprint", restore, { once: true });
    }
    try {
      window.print();
    } catch (error) {
      window.removeEventListener("afterprint", restore);
      restore();
      setToast(error.message);
    }
  }
  async function discard() {
    if (!window.confirm("Discard all unsaved seat edits?")) return;
    await api.discard(active.id);
    const x = await api.exam(active.id);
    setActive(x);
    setAssignments(JSON.parse(x.assignmentsJson));
    setOriginal(JSON.parse(x.originalJson));
    setToast("Unsaved edits discarded.");
  }
  async function saveRoom(e) {
    e.preventDefault();
    try {
      const layout = roomForm.layout;
      const configuredLayout = layout?.columnWise
        ? {
            ...layout,
            columns: layout.columns.map((column) => ({
              ...column,
              benches: column.benches.map((bench) => ({
                ...bench,
                positions: Math.max(1, +bench.positions || 1),
                singlePositions: Math.min(
                  Math.max(1, +bench.positions || 1),
                  Math.max(0, +(bench.singlePositions ?? bench.positions) || 0),
                ),
              })),
            })),
          }
        : layout;
      const x = { ...roomForm, layoutJson: JSON.stringify(configuredLayout) };
      delete x.layout;
      await api.room(x, roomForm.id);
      setRoomForm(null);
      refresh();
      setToast("Room saved.");
    } catch (e) {
      setToast(e.message);
    }
  }
  function editIssue(next) {
    if (ranges.length)
      for (const assignment of next) {
        const hits = ranges.filter(
          (rule) =>
            assignment.usn >= rule.startUsn.toUpperCase() &&
            assignment.usn <= rule.endUsn.toUpperCase() &&
            (!rule.semester || rule.semester === studentGroups[assignment.usn]),
        );
        if (hits.length !== 1 || hits[0].roomId !== assignment.seat.roomId)
          return `${assignment.usn} must remain in its configured room range.`;
      }
    if (active?.seatingMode === "MIXED")
      for (const room of rooms.filter((r) => chosen.includes(r.id))) {
        const layout = effectiveLayout(room, true), lanes = [],
          alternatingColumns = layout.columns.some((column) => column.benches.some((bench) => bench.positions >= 3));
        for (let ci = 0; ci < layout.columns.length; ci++) {
          const column = layout.columns[ci];
          const maxPositions = Math.max(0, ...column.benches.map((b) => b.positions));
          for (let position = 1; position <= maxPositions; position++) {
            const available = column.benches.filter(
              (b) => b.positions >= position && !b.blocked.includes(position),
            );
            if (!available.length) continue;
            const occupants = next.filter(
              (x) =>
                x.phase !== "OVERFLOW" &&
                x.seat.roomId === room.id &&
                x.seat.column === `C${ci + 1}` &&
                x.seat.position === position,
            );
            const groups = new Set(occupants.map((x) => studentGroups[x.usn]));
            if (groups.size > 1)
              return `${room.name}, column ${ci + 1}, position ${position} must contain one semester throughout the section.`;
            lanes.push({
              parity: ((alternatingColumns ? ci : 0) + position - 1) % 2,
              semester: occupants.length ? [...groups][0] : "",
              column: `C${ci + 1}`,
              position,
            });
          }
        }
        const first = lanes.find((lane) => lane.semester);
        if (first)
          for (const lane of lanes) {
            if (!lane.semester) continue;
            const expected = lane.parity === first.parity
              ? first.semester
              : first.semester === active.semester
                ? active.semesterB
                : active.semester;
            if (lane.semester !== expected)
              return `${room.name} must alternate semesters across its seating sections.`;
          }
        for (const overflow of next.filter(
          (x) => x.seat.roomId === room.id && x.phase === "OVERFLOW",
        )) {
          const single = effectiveLayout(room, false),
            column = single.columns[Number(overflow.seat.column.slice(1)) - 1],
            bench = column?.benches[overflow.seat.bench - 1];
          if (
            !bench ||
            overflow.seat.position > bench.positions ||
            bench.blocked.includes(overflow.seat.position)
          )
            return `${room.name} overflow must use an unblocked single-semester position.`;
        }
      }
    return "";
  }
  function move(usn, seat) {
    const next = assignments.map((x) => (x.usn === usn ? { ...x, seat } : x));
    const issue = editIssue(next);
    if (issue) {
      setToast(issue);
      return;
    }
    setAssignments(next);
    setSelectedStudent("");
  }
  function focusStudent(a) {
    setHighlightedUsn(a.usn);
    document
      .querySelector(`[data-seat-usn="${a.usn}"]`)
      ?.scrollIntoView({ behavior: "smooth", block: "center" });
  }
  function swap(a, b) {
    const next = assignments.map((x) =>
      x.usn === a.usn
        ? { ...x, seat: b.seat }
        : x.usn === b.usn
          ? { ...x, seat: a.seat }
          : x,
    );
    const issue = editIssue(next);
    if (issue) {
      setToast(issue);
      return;
    }
    setAssignments(next);
  }
  const studentGroups = JSON.parse(active?.studentGroupsJson || "{}");
  const importedStudents = JSON.parse(active?.importedJson || "[]");
  const studentNames = importedStudents.reduce((names, student) => {
    const usn = String(student.usn || "").trim().toUpperCase();
    if (!usn) return names;
    const name = displayStudentName(student);
    if (student.status === "VALID" && name !== "Name not available") names[usn] = name;
    else if (!names[usn]) names[usn] = name;
    return names;
  }, {});
  const semesterCounts = Object.values(studentGroups).reduce(
    (counts, semester) => ({
      ...counts,
      [semester]: (counts[semester] || 0) + 1,
    }),
    {},
  );
  const rangeReview = (() => {
    const students = JSON.parse(active?.studentsJson || "[]");
    let uncovered = 0,
      overlap = 0;
    const roomCounts = Object.fromEntries(
      rooms
        .filter((room) => chosen.includes(room.id))
        .map((room) => [room.id, { [active?.semester]: 0, [active?.semesterB]: 0 }]),
    );
    for (const usn of students) {
      const semester = studentGroups[usn];
      const hits = ranges.filter(
        (rule) =>
          usn >= rule.startUsn.toUpperCase() &&
          usn <= rule.endUsn.toUpperCase() &&
          (!rule.semester || rule.semester === semester),
      );
      if (hits.length === 0) uncovered++;
      if (hits.length > 1) overlap++;
      if (hits.length === 1 && roomCounts[hits[0].roomId] && roomCounts[hits[0].roomId][semester] !== undefined)
        roomCounts[hits[0].roomId][semester]++;
    }
    return { uncovered, overlap, roomCounts };
  })();
  const filtered = assignments.filter((a) =>
    a.usn.toLowerCase().includes(query.trim().toLowerCase()),
  );
  const normalizedLookup = query.trim().toUpperCase(),
    eligibleStudents = JSON.parse(active?.studentsJson || "[]"),
    matchingEligible = eligibleStudents.filter(
      (usn) => String(usn).trim().toUpperCase() === normalizedLookup,
    ),
    matchingAssignments = assignments.filter(
      (assignment) => assignment.usn.trim().toUpperCase() === normalizedLookup,
    ),
    importedStudent = importedStudents.find(
      (student) => String(student.usn || "").trim().toUpperCase() === normalizedLookup,
    ),
    studentName =
      importedStudent?.studentName ||
      importedStudent?.fullName ||
      importedStudent?.name ||
      "Name not available";
  const lookupResult = !normalizedLookup
    ? null
    : matchingAssignments.length > 1 || matchingEligible.length > 1
      ? { status: "duplicate", assignments: matchingAssignments }
      : matchingAssignments.length === 1
        ? { status: "allocated", assignment: matchingAssignments[0] }
        : matchingEligible.length === 1 || importedStudent
          ? { status: "unallocated" }
          : { status: "not-found" };
  useEffect(() => {
    if (lookupResult?.status !== "allocated") {
      setHighlightedUsn("");
      return;
    }
    const usn = lookupResult.assignment.usn;
    setHighlightedUsn(usn);
    const frame = requestAnimationFrame(() =>
      document
        .querySelector(`[data-seat-usn="${usn}"]`)
        ?.scrollIntoView({ behavior: "smooth", block: "center", inline: "center" }),
    );
    return () => cancelAnimationFrame(frame);
  }, [normalizedLookup, lookupResult?.status, lookupResult?.assignment?.usn, lookupResult?.assignment?.seat?.roomId]);
  const nav = [
    ["home", LayoutDashboard, "Dashboard"],
    ["roomsManage", DoorOpen, "Rooms"],
    ["new", CalendarPlus, "New arrangement"],
  ];
  return (
    <div className="shell">
      <aside className="sidebar">
        <div className="brand">
          <div className="brand-icon">I</div>
          <div>
            <b>SeatPlan</b>
            <small>ISE · 6th Floor</small>
          </div>
        </div>
        <div className="nav-label">WORKSPACE</div>
        {nav.map(([id, Icon, label]) => (
          <button
            key={id}
            className={`nav-item ${page === id ? "selected" : ""}`}
            onClick={() => {
              navigate(id);
              if (id === "roomsManage") refresh();
            }}
          >
            <Icon size={17} />
            {label}
          </button>
        ))}
        <div className="side-foot">
          <span className="status-dot" />
          6th Floor · ISE Department
        </div>
      </aside>
      <main className="main">
        <header className="topbar">
          <div className="crumb">
            <button className="back-button" onClick={navigateBack}>
              ← Back
            </button>
            ISE <ChevronRight size={13} /> 6th floor <ChevronRight size={13} />{" "}
            <b>
              {page === "home"
                ? "Dashboard"
                : page === "roomsManage"
                  ? "Room management"
                  : page === "new"
                    ? "Create exam"
                    : page === "import"
                      ? "Student import"
                      : page === "rooms"
                        ? "Select rooms"
                        : page === "configure"
                          ? "Room setup"
                          : "Arrangement review"}
            </b>
          </div>
          <div className="top-user">
            <span>Department staff</span>
            <div className="avatar">IS</div>
          </div>
        </header>
        <div className="content">
          {page === "home" && (
            <>
              <div className="eyebrow">
                INFORMATION SCIENCE & ENGINEERING · FLOOR 06
              </div>
              <div className="page-heading">
                <div>
                  <h1>Exam arrangements</h1>
                  <p>
                    Plan, allocate and print exam seating for your department.
                  </p>
                </div>
                <button className="primary" onClick={() => navigate("new")}>
                  <Plus size={17} /> Create arrangement
                </button>
              </div>
              <div className="stats">
                <div className="stat">
                  <span>Exam events</span>
                  <b>{exams.length}</b>
                  <small>Saved and in progress</small>
                </div>
                <div className="stat">
                  <span>Active rooms</span>
                  <b>{rooms.filter((r) => r.enabled).length}</b>
                  <small>On the 6th floor</small>
                </div>
                <div className="stat">
                  <span>Upcoming</span>
                  <b>{exams.filter((e) => !e.saved).length}</b>
                  <small>Draft arrangements</small>
                </div>
              </div>
              <section className="panel">
                <div className="panel-head">
                  <div>
                    <h2>Recent exam events</h2>
                    <p>Your department’s arrangements</p>
                  </div>
                  <button
                    className="quiet"
                    onClick={() => {
                      navigate("roomsManage");
                      refresh();
                    }}
                  >
                    Manage rooms <ArrowRight size={15} />
                  </button>
                </div>
                {exams.length === 0 ? (
                  <div className="empty">
                    <div className="empty-icon">
                      <CalendarPlus />
                    </div>
                    <b>No exam arrangements yet</b>
                    <span>
                      Create an exam event to import eligible students and start
                      seating.
                    </span>
                    <button
                      className="secondary"
                      onClick={() => navigate("new")}
                    >
                      Create first arrangement <ArrowRight size={15} />
                    </button>
                  </div>
                ) : (
                  <div className="event-list">
                    {exams
                      .slice()
                      .reverse()
                      .map((x) => (
                        <div className="event-entry" key={x.id}>
                          <button
                            className="event-row"
                            onClick={() => openExam(x)}
                          >
                            <div className="event-icon">
                              <Users size={18} />
                            </div>
                            <div className="event-main">
                              <b>{x.name}</b>
                              <span>
                                {semestersLabel(x)} · {x.section} ·{" "}
                                {x.academicYear} {x.term}
                              </span>
                            </div>
                            <span className={`badge ${x.saved ? "good" : ""}`}>
                              {x.saved ? "Saved" : "Draft"}
                            </span>
                            <span className="event-date">
                              {x.examDate || "Date not set"}
                            </span>
                            <ChevronRight size={17} />
                          </button>
                          <button
                            className="delete-arrangement"
                            title="Delete arrangement"
                            onClick={(e) => {
                              e.stopPropagation();
                              removeExam(x);
                            }}
                          >
                            <Trash2 size={15} />
                            Delete
                          </button>
                        </div>
                      ))}
                  </div>
                )}
              </section>
              <div className="info-note">
                <CheckCircle2 size={17} />
                <span>
                  <b>Built for ISE on floor 6</b> · Room layouts are editable
                  and each position is represented individually.
                </span>
              </div>
            </>
          )}
          {page === "new" && (
            <>
              <div className="eyebrow">NEW EVENT · STEP 1 OF 4</div>
              <div className="page-heading">
                <div>
                  <h1>Create exam event</h1>
                  <p>
                    Enter the exam details that will appear on the seating plan.
                  </p>
                </div>
                <span className="step-tag">1 / 4</span>
              </div>
              <form className="panel form-panel" onSubmit={createExam}>
                <div className="section-title">Exam details</div>
                <div className="form-grid">
                  <label className="wide">
                    Exam or test name
                    <input
                      required
                      value={examForm.name}
                      onChange={(e) =>
                        setExamForm({ ...examForm, name: e.target.value })
                      }
                      placeholder="e.g. Data Structures — Internal Assessment 2"
                    />
                  </label>
                  <label>
                    {examForm.seatingMode === "MIXED"
                      ? "First semester"
                      : "Semester"}
                    <input
                      required
                      value={examForm.semester}
                      onChange={(e) =>
                        setExamForm({ ...examForm, semester: e.target.value })
                      }
                      placeholder="e.g. 3rd Semester"
                    />
                  </label>
                  <label>
                    Seating mode
                    <select
                      value={examForm.seatingMode}
                      onChange={(e) =>
                        setExamForm({
                          ...examForm,
                          seatingMode: e.target.value,
                        })
                      }
                    >
                      <option value="SINGLE">Single semester</option>
                      <option value="MIXED">Combine two semesters</option>
                    </select>
                  </label>
                  {examForm.seatingMode === "MIXED" && (
                    <>
                      <label>
                        Second semester
                        <input
                          required
                          value={examForm.semesterB}
                          onChange={(e) =>
                            setExamForm({
                              ...examForm,
                              semesterB: e.target.value,
                            })
                          }
                          placeholder="e.g. 5th Semester"
                        />
                      </label>
                      <label className="wide">
                        Three-seat bench pattern
                        <select
                          value={examForm.mixPattern}
                          onChange={(e) =>
                            setExamForm({
                              ...examForm,
                              mixPattern: e.target.value,
                            })
                          }
                        >
                          <option value="B_A_B">
                            {examForm.semesterB || "Second semester"} –{" "}
                            {examForm.semester || "First semester"} –{" "}
                            {examForm.semesterB || "Second semester"} (
                            {examForm.semester || "First semester"} in the
                            middle)
                          </option>
                          <option value="A_B_A">
                            {examForm.semester || "First semester"} –{" "}
                            {examForm.semesterB || "Second semester"} –{" "}
                            {examForm.semester || "First semester"} (
                            {examForm.semesterB || "Second semester"} in the
                            middle)
                          </option>
                        </select>
                        <small>
                          Triple patterns use benches with exactly three
                          available positions. Remaining students fill other
                          open seats normally.
                        </small>
                      </label>
                      <div className="info-note wide">
                        <span>
                          Upload one or more workbooks. Assign the semester for
                          each sheet or imported row when the source does not
                          identify it.
                        </span>
                      </div>
                    </>
                  )}
                  <label>
                    Section or course label{" "}
                    <span className="optional">Optional</span>
                    <input
                      value={examForm.section}
                      onChange={(e) =>
                        setExamForm({ ...examForm, section: e.target.value })
                      }
                      placeholder="e.g. Section A"
                    />
                  </label>
                  <label>
                    Academic year
                    <input
                      required
                      value={examForm.academicYear}
                      onChange={(e) =>
                        setExamForm({
                          ...examForm,
                          academicYear: e.target.value,
                        })
                      }
                    />
                  </label>
                  <label>
                    Term
                    <select
                      value={examForm.term}
                      onChange={(e) =>
                        setExamForm({ ...examForm, term: e.target.value })
                      }
                    >
                      <option>Odd</option>
                      <option>Even</option>
                      <option>Summer</option>
                      <option>Other</option>
                    </select>
                  </label>
                  <label>
                    Exam date
                    <input
                      type="date"
                      required
                      value={examForm.examDate}
                      onChange={(e) =>
                        setExamForm({ ...examForm, examDate: e.target.value })
                      }
                    />
                  </label>
                  <label className="wide">
                    Notes <span className="optional">Optional</span>
                    <textarea
                      rows="3"
                      value={examForm.notes}
                      onChange={(e) =>
                        setExamForm({ ...examForm, notes: e.target.value })
                      }
                      placeholder="Instructions or details for staff"
                    />
                  </label>
                </div>
                <div className="form-actions">
                  <button
                    className="secondary"
                    type="button"
                    onClick={() => navigate("home")}
                  >
                    Cancel
                  </button>
                  <button className="primary">
                    Save and import students <ArrowRight size={16} />
                  </button>
                </div>
              </form>
            </>
          )}
          {page === "import" && (
            <>
              <div className="eyebrow">NEW EVENT · STEP 2 OF 4</div>
              <div className="page-heading">
                <div>
                  <h1>Import eligible students</h1>
                  <p>
                    {active?.name} · Review every imported USN before
                    continuing.
                  </p>
                </div>
                <span className="step-tag">2 / 4</span>
              </div>
              <section className="panel">
                {active?.seatingMode === "MIXED" ? (
                  <>
                    <p className="helper">
                      Upload one workbook for each selected semester. The
                      dropdown is authoritative for every valid USN in that
                      file; USN prefixes, filenames and worksheet names are not
                      used to guess semester.
                    </p>
                    <div className="mixed-upload-slots">
                      {mixedUploads.map((slot, index) => (
                        <div className="mixed-upload-slot" key={index}>
                          <div>
                            <h2>
                              {index === 0
                                ? "Semester file A"
                                : "Semester file B"}
                            </h2>
                            <b>{slot.file?.name || "No workbook selected"}</b>
                          </div>
                          <label>
                            Semester in this file
                            <select
                              disabled={!!slot.file && !slot.sourceId}
                              value={slot.semesterGroup}
                              onChange={(e) =>
                                changeMixedSemester(index, e.target.value)
                              }
                            >
                              <option value="A">{active.semester}</option>
                              <option value="B">{active.semesterB}</option>
                            </select>
                          </label>
                          <label className="file-picker">
                            Choose .xlsx or .xls
                            <input
                              type="file"
                              accept=".xlsx,.xls"
                              onChange={(e) =>
                                importMixedFile(index, e.target.files?.[0])
                              }
                            />
                          </label>
                          <small>
                            {slot.sourceId
                              ? `${preview.filter((r) => r.sourceId === slot.sourceId && r.status === "VALID").length} valid · ${preview.filter((r) => r.sourceId === slot.sourceId && r.status === "DUPLICATE").length} duplicates · ${preview.filter((r) => r.sourceId === slot.sourceId && r.status === "INVALID" && r.message === "Blank USN").length} blank · ${preview.filter((r) => r.sourceId === slot.sourceId && r.status === "INVALID" && r.message !== "Blank USN").length} invalid`
                              : "Expected format: one sheet, a USN column, one USN per row."}
                          </small>
                        </div>
                      ))}
                    </div>
                    {importMeta.map((source) => (
                      <div
                        className="source-map"
                        key={`${source.sourceId}-${source.sheetIndex}`}
                      >
                        <div>
                          <b>
                            {source.fileName} · {source.sheetName}
                          </b>
                          <small>
                            Semester:{" "}
                            {source.semesterGroup === "A"
                              ? active.semester
                              : active.semesterB}
                          </small>
                        </div>
                        <label>
                          USN column
                          <select
                            value={source.detectedColumn}
                            onChange={(e) =>
                              reloadSheet(source, +e.target.value, -2)
                            }
                          >
                            {source.headers.map((h, i) => (
                              <option key={i} value={i}>
                                {h || `Column ${i + 1}`}
                              </option>
                            ))}
                          </select>
                        </label>
                      </div>
                    ))}
                  </>
                ) : (
                  <>
                    <div className="upload-box">
                      <Upload size={22} />
                      <b>Choose an Excel workbook</b>
                      <span>
                        Accepts .xlsx and .xls · USNs are read as text
                      </span>
                      <input
                        type="file"
                        accept=".xlsx,.xls"
                        onChange={(e) =>
                          importFiles(
                            e.target.files?.length ? [e.target.files[0]] : [],
                          )
                        }
                      />
                    </div>
                    {importMeta.map((source) => (
                      <div
                        className="source-map"
                        key={`${source.sourceId}-${source.sheetIndex}`}
                      >
                        <div>
                          <b>
                            {source.fileName} · {source.sheetName}
                          </b>
                          <small>
                            {
                              source.rows.filter((r) => r.status === "VALID")
                                .length
                            }{" "}
                            valid USNs ·{" "}
                            {
                              source.rows.filter((r) => r.status !== "VALID")
                                .length
                            }{" "}
                            need review
                          </small>
                        </div>
                        <label>
                          USN column
                          <select
                            value={source.detectedColumn}
                            onChange={(e) =>
                              reloadSheet(
                                source,
                                +e.target.value,
                                source.semesterColumn < 0
                                  ? -1
                                  : source.semesterColumn,
                              )
                            }
                          >
                            {source.headers.map((h, i) => (
                              <option key={i} value={i}>
                                {h || `Column ${i + 1}`}
                              </option>
                            ))}
                          </select>
                        </label>
                        <label>
                          Semester column
                          <select
                            value={
                              source.semesterColumn < 0
                                ? -2
                                : source.semesterColumn
                            }
                            onChange={(e) =>
                              reloadSheet(
                                source,
                                source.detectedColumn,
                                +e.target.value,
                              )
                            }
                          >
                            <option value="-2">No semester column</option>
                            {source.headers.map((h, i) => (
                              <option key={i} value={i}>
                                {h || `Column ${i + 1}`}
                              </option>
                            ))}
                          </select>
                        </label>
                      </div>
                    ))}
                  </>
                )}
                <p className="helper">
                  Review, correct or exclude each row. Editing a USN changes
                  this import preview, not the source workbook.
                </p>
                {preview && (
                  <>
                    <div className="preview-head">
                      <div>
                        <h2>Import preview</h2>
                        <p>
                          {preview.length} source rows ·{" "}
                          {preview.filter((r) => r.status === "VALID").length}{" "}
                          valid ·{" "}
                          {
                            preview.filter((r) => r.status === "DUPLICATE")
                              .length
                          }{" "}
                          duplicates ·{" "}
                          {
                            preview.filter(
                              (r) =>
                                r.status === "INVALID" &&
                                r.message === "Blank USN",
                            ).length
                          }{" "}
                          blank ·{" "}
                          {
                            preview.filter(
                              (r) =>
                                r.status === "INVALID" &&
                                r.message !== "Blank USN",
                            ).length
                          }{" "}
                          invalid
                        </p>
                      </div>
                      <button className="primary" onClick={continueStudents}>
                        Use valid rows <ArrowRight size={16} />
                      </button>
                    </div>
                    <div className="import-search-row">
                      <label className="search"><Search size={17} /><input aria-label="Search imported students by USN" placeholder="Search imported students by USN…" value={importSearch} onChange={(e) => setImportSearch(e.target.value)} /></label>
                      <span>{preview.length} imported rows · {preview.filter((r) => r.status === "VALID").length} valid</span>
                    </div>
                    {importSearch && !preview.some((r) => (r.usn || "").toUpperCase().includes(importSearch.trim().toUpperCase())) && <p className="import-no-match" role="status">No imported student matches “{importSearch}”.</p>}
                    <div className="table-wrap">
                      <table>
                        <thead>
                          <tr>
                            <th>Source / sheet · row</th>
                            <th>USN</th>
                            <th>Student Name</th>
                            <th>Semester</th>
                            <th>Check</th>
                            <th>Message</th>
                            <th></th>
                          </tr>
                        </thead>
                        <tbody>
                          {preview.map((r, i) => ({ r, i })).filter(({ r }) => !importSearch || (r.usn || "").toUpperCase().includes(importSearch.trim().toUpperCase())).map(({ r, i }) => (
                            <tr
                              key={`${r.sourceId}-${r.sheetIndex}-${r.row}-${i}`}
                            >
                              <td>
                                {r.fileName} · {r.sheetName} · {r.row}
                              </td>
                              <td>
                                <input
                                  className="inline-input"
                                  value={r.usn}
                                  onChange={(e) =>
                                    setPreview((p) =>
                                      applyImportDuplicateChecks(
                                        p.map((x, j) =>
                                          j === i
                                            ? {
                                                ...x,
                                                usn: e.target.value
                                                  .trim()
                                                  .toUpperCase(),
                                                status: /^[A-Z0-9]{8,20}$/.test(
                                                  e.target.value.trim(),
                                                )
                                                  ? "VALID"
                                                  : "INVALID",
                                                message:
                                                  /^[A-Z0-9]{8,20}$/.test(
                                                    e.target.value.trim(),
                                                  )
                                                    ? "Manually corrected"
                                                    : "Expected 8–20 letters or digits",
                                                semesterGroup:
                                                  active.seatingMode === "MIXED"
                                                    ? x.semesterGroup
                                                    : "",
                                              }
                                            : x,
                                        ),
                                      ),
                                    )
                                  }
                                />
                              </td>
                              <td className="student-name-cell">{displayStudentName(r)}</td>
                              <td>
                                {active.seatingMode === "MIXED"
                                  ? r.semesterGroup === "A"
                                    ? active.semester
                                    : active.semesterB
                                  : r.sourceSemester || active.semester}
                              </td>
                              <td>
                                <span
                                  className={`badge ${r.status === "VALID" ? "good" : "warn"}`}
                                >
                                  {r.status}
                                </span>
                              </td>
                              <td>{r.message}</td>
                              <td>
                                <button
                                  className="icon-btn"
                                  title="Exclude row"
                                  onClick={() =>
                                    setPreview((p) =>
                                      p.filter((_, j) => j !== i),
                                    )
                                  }
                                >
                                  <Trash2 size={15} />
                                </button>
                              </td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  </>
                )}
              </section>
            </>
          )}
          {page === "rooms" && (
            <>
              <div className="eyebrow">NEW EVENT · STEP 3 OF 4</div>
              <div className="page-heading">
                <div>
                  <h1>Select exam rooms</h1>
                  <p>
                    Eligible students:{" "}
                    <b>{JSON.parse(active?.studentsJson || "[]").length}</b> ·
                    Choose the rooms available for this exam.
                  </p>
                </div>
                <span className="step-tag">3 / 4</span>
              </div>
              {rooms.length === 0 && (
                <div className="info-note">
                  <AlertCircle size={17} />
                  No rooms available. Add rooms from Room management.
                </div>
              )}
              <div className="room-cards">
                {rooms
                  .filter((r) => r.enabled)
                  .map((r) => {
                    const count = (() => {
                      try {
                        return layoutCapacity(effectiveLayout(r, mixedMode));
                      } catch {
                        return 0;
                      }
                    })();
                    return (
                      <label
                        className={`room-card ${chosen.includes(r.id) ? "checked" : ""}`}
                        key={r.id}
                      >
                        <input
                          type="checkbox"
                          checked={chosen.includes(r.id)}
                          onChange={(e) =>
                            setChosen(
                              e.target.checked
                                ? [...chosen, r.id]
                                : chosen.filter((x) => x !== r.id),
                            )
                          }
                        />
                        <div>
                          <b>{r.name}</b>
                          <span>
                            {r.description} · Floor {r.floor}
                          </span>
                          <small>
                            {count} seats ·{" "}
                            {JSON.parse(r.layoutJson).columns.length} columns
                          </small>
                        </div>
                        <span className="room-check">✓</span>
                      </label>
                    );
                  })}
              </div>
              <div className="capacity-banner">
                <span>Selected capacity</span>
                <b>{capacity} seats</b>
                <span
                  className={
                    capacity < JSON.parse(active?.studentsJson || "[]").length
                      ? "danger-text"
                      : "good-text"
                  }
                >
                  {capacity < JSON.parse(active?.studentsJson || "[]").length
                    ? `${JSON.parse(active?.studentsJson || "[]").length - capacity} additional seats needed`
                    : `${capacity - JSON.parse(active?.studentsJson || "[]").length} seats will remain empty`}
                </span>
              </div>
              <div className="bottom-actions">
                <button
                  className="secondary"
                  onClick={() => navigate("import")}
                >
                  Back
                </button>
                <button
                  disabled={!chosen.length}
                  className="primary"
                  onClick={chooseRooms}
                >
                  Configure layouts <ArrowRight size={16} />
                </button>
              </div>
            </>
          )}
          {page === "configure" && (
            <>
              <div className="eyebrow">NEW EVENT · STEP 4 OF 4</div>
              <div className="page-heading">
                <div>
                  <h1>Confirm room layouts</h1>
                  <p>
                    Review configured seating positions for each selected room.
                  </p>
                </div>
                <span className="step-tag">4 / 4</span>
              </div>
              <div className="layout-room-list">
                {rooms
                  .filter((r) => chosen.includes(r.id))
                  .map((r) => {
                    const l = effectiveLayout(r, mixedMode);
                    return (
                      <div className="panel layout-room" key={r.id}>
                        <div className="panel-head">
                          <div>
                            <h2>{r.name}</h2>
                            <p>
                              {r.description} · Floor {r.floor} ·{" "}
                              {l.columns.reduce(
                                (s, c) =>
                                  s +
                                  c.benches.reduce(
                                    (t, b) =>
                                      t + b.positions - b.blocked.length,
                                    0,
                                  ),
                                0,
                              )}{" "}
                              available seats
                            </p>
                          </div>
                          <button
                            className="quiet"
                            onClick={() => {
                              setRoomForm({
                                ...r,
                                layout: JSON.parse(r.layoutJson),
                              });
                              navigate("roomsManage");
                            }}
                          >
                            Edit layout
                          </button>
                        </div>
                        <div className="mini-layout">
                          {l.columns.map((c, i) => (
                            <div key={i}>
                              <b>Column {i + 1}</b>
                              {c.benches.map((b, j) => (
                                <span key={j}>
                                  B{j + 1} · {b.positions - b.blocked.length}{" "}
                                  open
                                </span>
                              ))}
                            </div>
                          ))}
                        </div>
                      </div>
                    );
                  })}
              </div>
                <div className="info-note">
                <span>
                  Mixed seating assigns each unblocked position lane down a room column to one semester, then alternates semesters across lanes. Regular rooms use three positions per bench; special rooms use their saved per-bench capacities and blocked positions.
                </span>
              </div>
              <section className="panel range-panel">
                <div className="panel-head">
                  <div>
                    <h2>Balanced USN ranges</h2>
                    <p>
                      Suggestions use each imported student's semester mapping and actual alternating-lane capacity. USNs stay sequential within each semester and are divided into room ranges without random selection. Edit a range's semester and endpoints to make a manual change.
                    </p>
                  </div>
                  <button
                    type="button"
                    className="secondary small"
                    onClick={useSuggestedRanges}
                    disabled={suggestionPending}
                  >
                    {suggestionPending ? "Suggesting…" : "Suggest balanced ranges"}
                  </button>
                </div>
                {rooms
                  .filter((r) => chosen.includes(r.id))
                  .map((room) => (
                    <div className="room-range-block" key={room.id}>
                      <h3>
                        {room.name}
                        {active.seatingMode === "MIXED" && (
                          <small>
                            {` · ${active.semester}: ${rangeReview.roomCounts[room.id]?.[active.semester] || 0} · ${active.semesterB}: ${rangeReview.roomCounts[room.id]?.[active.semesterB] || 0} · ${effectiveCapacity(room, true)} available seats`}
                          </small>
                        )}
                      </h3>
                      {ranges.map(
                        (rule, index) =>
                          rule.roomId === room.id && (
                            <div
                              className="range-row"
                              key={`${rule.roomId}-${rule.semester || ""}-${rule.startUsn}-${rule.endUsn}`}
                            >
                              {active.seatingMode === "MIXED" && (
                                <label>
                                  Semester
                                  <select
                                    value={rule.semester || active.semester}
                                    onChange={(e) =>
                                      editRange(index, "semester", e.target.value)
                                    }
                                  >
                                    <option value={active.semester}>{active.semester}</option>
                                    <option value={active.semesterB}>{active.semesterB}</option>
                                  </select>
                                </label>
                              )}
                              <label>
                                First USN
                                <input
                                  value={rule.startUsn}
                                  onChange={(e) =>
                                    editRange(index, "startUsn", e.target.value)
                                  }
                                  placeholder="e.g. 1BI24IS001"
                                />
                              </label>
                              <span className="range-through">through</span>
                              <label>
                                Last USN
                                <input
                                  value={rule.endUsn}
                                  onChange={(e) =>
                                    editRange(index, "endUsn", e.target.value)
                                  }
                                  placeholder="e.g. 1BI24IS040"
                                />
                              </label>
                              <small>
                                {rule.startUsn && rule.endUsn
                                  ? JSON.parse(
                                      active.studentsJson || "[]",
                                    ).filter(
                                      (u) =>
                                        u >= rule.startUsn &&
                                        u <= rule.endUsn &&
                                        (!rule.semester ||
                                          studentGroups[u] === rule.semester),
                                    ).length + " eligible students"
                                  : "Enter both endpoints"}
                              </small>
                              <button
                                type="button"
                                className="quiet"
                                onClick={() => removeRange(index)}
                              >
                                Remove
                              </button>
                            </div>
                          ),
                      )}
                      <button
                        type="button"
                        className="secondary small"
                        onClick={() => addRange(room.id)}
                      >
                        <Plus size={14} /> Add range
                      </button>
                    </div>
                  ))}
                <div
                  className={`info-note ${rangeReview.uncovered || rangeReview.overlap ? "danger-note" : ""}`}
                >
                  <span>
                    {rangeReview.uncovered || rangeReview.overlap
                      ? `${rangeReview.uncovered} eligible students are uncovered; ${rangeReview.overlap} match overlapping ranges. Resolve these range errors before generation. Unequal semester counts in a room are allowed; overflow uses single-semester seating.`
                      : `All ${JSON.parse(active?.studentsJson || "[]").length} eligible USNs match exactly one room range. Unequal semester counts are allowed; remaining students use single-semester overflow seating.`}
                  </span>
                </div>
              </section>
              <div className="capacity-banner">
                <span>
                  Room capacity ·{" "}
                  {JSON.parse(active?.studentsJson || "[]").length} eligible
                </span>
                <b>{capacity} seats</b>
                <span
                  className={
                    capacity >= JSON.parse(active?.studentsJson || "[]").length
                      ? "good-text"
                      : "danger-text"
                  }
                >
                  {capacity >= JSON.parse(active?.studentsJson || "[]").length
                    ? `${capacity - JSON.parse(active?.studentsJson || "[]").length} spare`
                    : `${JSON.parse(active?.studentsJson || "[]").length - capacity} additional seats needed`}
                </span>
              </div>
              <div className="bottom-actions">
                <button className="secondary" onClick={() => navigate("rooms")}>
                  Back
                </button>
                <button
                  disabled={
                    capacity <
                      JSON.parse(active?.studentsJson || "[]").length ||
                    rangeReview.uncovered > 0 ||
                    rangeReview.overlap > 0
                  }
                  className="primary"
                  onClick={() => generate()}
                >
                  <MoveRight size={16} /> Preview room allocation
                </button>
              </div>
            </>
          )}
          {page === "roomsManage" && (
            <>
              <div className="eyebrow">FLOOR 06 · ISE</div>
              <div className="page-heading">
                <div>
                  <h1>Room management</h1>
                  <p>
                    Configure room layouts and availability for this department.
                  </p>
                </div>
                <div className="btn-row">
                  <button
                    className="secondary"
                    onClick={async () => {
                      await api.samples();
                      refresh();
                      setToast("Editable sample rooms added.");
                    }}
                  >
                    Add sample rooms
                  </button>
                  <button
                    className="primary"
                    onClick={() =>
                      setRoomForm({
                        name: "",
                        floor: 6,
                        description: "Regular classroom",
                        mode: "DEFAULT",
                        enabled: true,
                        layout: emptyLayout(),
                      })
                    }
                  >
                    <Plus size={16} /> Add room
                  </button>
                </div>
              </div>
              <div className="room-manage-list">
                {rooms.map((r) => (
                  <div className="panel manage-room" key={r.id}>
                    <div className="manage-room-top">
                      <div className="room-number">
                        <DoorOpen size={18} />
                      </div>
                      <div className="manage-title">
                        <b>{r.name}</b>
                        <span>
                          {r.description} · Floor {r.floor} ·{" "}
                          {r.mode === "SPECIAL"
                            ? "Special room"
                            : "Default room"}
                        </span>
                      </div>
                      <span className={`badge ${r.enabled ? "good" : "warn"}`}>
                        {r.enabled ? "Enabled" : "Disabled"}
                      </span>
                      <button
                        className="secondary small"
                        onClick={() => {
                          setRoomForm({
                            ...r,
                            layout: JSON.parse(r.layoutJson),
                          });
                          window.scrollTo(0, 0);
                        }}
                      >
                        Edit
                      </button>
                    </div>
                    <div className="manage-details">
                      <span>
                        {JSON.parse(r.layoutJson).columns.length} columns
                      </span>
                      <span>
                        {JSON.parse(r.layoutJson)
                          .columns.map((c) => c.benches.length)
                          .join(" / ")}{" "}
                        benches per column
                      </span>
                      <span>
                        {JSON.parse(r.layoutJson).columns.reduce(
                          (s, c) =>
                            s +
                            c.benches.reduce(
                              (t, b) => t + b.positions - b.blocked.length,
                              0,
                            ),
                          0,
                        )}{" "}
                        available seats
                      </span>
                      <button
                        className="quiet"
                        onClick={async () => {
                          await api.room({ ...r, enabled: !r.enabled }, r.id);
                          refresh();
                        }}
                      >
                        {r.enabled ? "Disable room" : "Enable room"}
                      </button>
                    </div>
                  </div>
                ))}
              </div>
              {rooms.length === 0 && (
                <section className="panel empty">
                  <div className="empty-icon">
                    <DoorOpen />
                  </div>
                  <b>No rooms configured</b>
                  <span>
                    Add rooms or start with clearly editable sample rooms.
                  </span>
                </section>
              )}
              {roomForm && (
                <form className="panel room-form" onSubmit={saveRoom}>
                  <div className="panel-head">
                    <div>
                      <h2>{roomForm.id ? "Edit room" : "Add a room"}</h2>
                      <p>
                        Define the room identity and its available positions.
                      </p>
                    </div>
                    <button
                      type="button"
                      className="icon-btn"
                      onClick={() => setRoomForm(null)}
                    >
                      ×
                    </button>
                  </div>
                  <div className="form-grid">
                    <label>
                      Room number or name
                      <input
                        required
                        value={roomForm.name}
                        onChange={(e) =>
                          setRoomForm({ ...roomForm, name: e.target.value })
                        }
                        placeholder="e.g. 612 (Lab)"
                      />
                    </label>
                    <label>
                      Floor
                      <input
                        type="number"
                        value={roomForm.floor}
                        onChange={(e) =>
                          setRoomForm({ ...roomForm, floor: +e.target.value })
                        }
                      />
                    </label>
                    <label>
                      Room type / description
                      <input
                        value={roomForm.description}
                        onChange={(e) =>
                          setRoomForm({
                            ...roomForm,
                            description: e.target.value,
                          })
                        }
                      />
                    </label>
                    <label>
                      Layout mode
                      <select
                        value={roomForm.mode}
                        onChange={(e) =>
                          setRoomForm({ ...roomForm, mode: e.target.value })
                        }
                      >
                        <option value="DEFAULT">Default room</option>
                        <option value="SPECIAL">Special room</option>
                      </select>
                    </label>
                  </div>
                  <LayoutEditor
                    value={roomForm.layout}
                    mode={roomForm.mode}
                    onChange={(layout) => setRoomForm({ ...roomForm, layout })}
                  />
                  <div className="form-actions">
                    <button
                      type="button"
                      className="secondary"
                      onClick={() => setRoomForm(null)}
                    >
                      Cancel
                    </button>
                    <button className="primary">Save room</button>
                  </div>
                </form>
              )}
            </>
          )}
          {page === "review" && active && (
            <>
              <div className="eyebrow">
                {semestersLabel(active)} · {active.section} ·{" "}
                {active.academicYear} {active.term.toUpperCase()}
              </div>
              <div className="page-heading">
                <div>
                  <h1>{active.name}</h1>
                  <p>
                    {active.examDate} · ISE Department · 6th Floor{" "}
                    <span className={`badge ${active.saved ? "good" : "warn"}`}>
                      {active.saved
                        ? "Saved arrangement"
                        : dirty
                          ? "Unsaved changes"
                          : "Draft"}
                    </span>
                  </p>
                </div>
                <div className="btn-row">
                  <button
                    className="secondary"
                    disabled={!!active.arrangementWarning}
                    onClick={() => printArrangement()}
                  >
                    <Printer size={16} /> Print / export
                  </button>
                  <button
                    className="primary prominent"
                    onClick={() => navigate("configure")}
                  >
                    <MoveRight size={16} /> Change room ranges
                  </button>
                </div>
              </div>
              {active.arrangementWarning && (
                <div className="error-note" role="alert">
                  <AlertCircle size={17} />
                  <span>{active.arrangementWarning}</span>
                </div>
              )}
              <div className="action-explain">
                <b>
                  {active.seatingMode === "MIXED"
                    ? "Mixed-semester seating"
                    : "Room-range allocation"}
                </b>{" "}
                {active.seatingMode === "MIXED"
                  ? `Mixed seating follows the alternating semester sections in the reference layout. Students follow sequential USN order down the sections assigned to their semester. Imported totals: ${active.semester} ${semesterCounts[active.semester] || 0}; ${active.semesterB} ${semesterCounts[active.semesterB] || 0}.`
                  : "Each USN goes to the room whose inclusive range contains it."}{" "}
                Change the ranges to prepare a revised proposal; manual edits
                below move or swap particular students.
              </div>
              <div className="validation-strip">
                <CheckCircle2 size={18} />
                <span>
                  <b>{assignments.length} assigned</b> of{" "}
                  {JSON.parse(active.studentsJson || "[]").length} eligible
                </span>
                <span>{capacity - assignments.length} seats unused</span>
                <span>
                  {JSON.parse(active.excludedJson || "[]").length} excluded
                </span>
                <b className="valid-text">✓ Every included USN exactly once</b>
              </div>
              {active.seatingMode === "MIXED" && <div className="semester-legend" aria-label="Semester colour legend">
                <b>Semester colours</b>
                {[...new Set(Object.values(studentGroups).filter(Boolean))].sort((a, b) => a.localeCompare(b)).map((semester) => <span key={semester} style={semesterSeatStyle(semester, Object.values(studentGroups))}><i />{semester}</span>)}
              </div>}
              <div className="review-tools">
                <div className="student-search">
                  <label className="search">
                    <Search size={17} />
                    <input
                      aria-label="Search student by complete USN"
                      placeholder="Search student by USN…"
                      value={query}
                      onChange={(e) => setQuery(e.target.value)}
                      onKeyDown={(e) => {
                        if (e.key === "Escape") {
                          setQuery("");
                          setHighlightedUsn("");
                        }
                      }}
                    />
                  </label>
                  {query && (
                    <button
                      type="button"
                      className="clear-search"
                      onClick={() => {
                        setQuery("");
                        setHighlightedUsn("");
                      }}
                    >
                      Clear
                    </button>
                  )}
                </div>
                <label className="move-select">
                  {selectedStudent
                    ? `Move ${selectedStudent} to an open seat:`
                    : "Select a USN to move"}
                  <select
                    disabled={!selectedStudent}
                    onChange={(e) => {
                      const [roomId, col, bench, pos] =
                        e.target.value.split("|");
                      move(selectedStudent, {
                        roomId: +roomId,
                        room: rooms.find((r) => r.id === +roomId).name,
                        column: col,
                        bench: +bench,
                        position: +pos,
                      });
                    }}
                  >
                    <option value="">Choose destination…</option>
                    {rooms
                      .filter((r) => chosen.includes(r.id))
                      .flatMap((r) => {
                        const l = effectiveLayout(r, mixedMode),
                          occupied = new Set(
                            assignments
                              .filter((a) => a.seat.roomId === r.id)
                              .map(
                                (a) =>
                                  `${a.seat.column}|${a.seat.bench}|${a.seat.position}`,
                              ),
                          );
                        return l.columns.flatMap((c, ci) =>
                          c.benches.flatMap((b, bi) =>
                            Array.from({ length: b.positions }, (_, pi) => ({
                              room: r,
                              seat: {
                                roomId: r.id,
                                room: r.name,
                                column: `C${ci + 1}`,
                                bench: bi + 1,
                                position: pi + 1,
                              },
                              blocked: b.blocked.includes(pi + 1),
                            }))
                              .filter(
                                (x) =>
                                  !x.blocked &&
                                  !occupied.has(
                                    `${x.seat.column}|${x.seat.bench}|${x.seat.position}`,
                                  ),
                              )
                              .map((x) => (
                                <option
                                  key={`${r.id}-${x.seat.column}-${x.seat.bench}-${x.seat.position}`}
                                  value={`${r.id}|${x.seat.column}|${x.seat.bench}|${x.seat.position}`}
                                >
                                  {r.name} · {x.seat.column} · Bench{" "}
                                  {x.seat.bench} · Position {x.seat.position}
                                </option>
                              )),
                          ),
                        );
                      })}
                  </select>
                </label>
                <span className="swap-hint">
                  To swap, select a student, then click another assigned seat.
                </span>
              </div>
              {lookupResult && (
                <div
                  className={`student-search-result ${lookupResult.status}`}
                  aria-live="polite"
                  role={lookupResult.status === "not-found" || lookupResult.status === "duplicate" ? "alert" : "status"}
                >
                  {lookupResult.status === "allocated" ? (
                    <>
                      <b>Allocated seat found</b>
                      <dl>
                        <div><dt>Name</dt><dd>{studentName}</dd></div>
                        <div><dt>USN</dt><dd>{lookupResult.assignment.usn}</dd></div>
                        <div><dt>Semester</dt><dd>{studentGroups[lookupResult.assignment.usn] || "Not recorded"}</dd></div>
                        <div><dt>Room</dt><dd>{lookupResult.assignment.seat.room}</dd></div>
                        <div><dt>Column</dt><dd>{lookupResult.assignment.seat.column.replace(/^C/, "")}</dd></div>
                        <div><dt>Bench</dt><dd>{lookupResult.assignment.seat.bench}</dd></div>
                        <div><dt>Position</dt><dd>{lookupResult.assignment.seat.position}</dd></div>
                        {lookupResult.assignment.phase === "OVERFLOW" && (
                          <div><dt>Allocation</dt><dd>Single-semester overflow</dd></div>
                        )}
                      </dl>
                    </>
                  ) : lookupResult.status === "unallocated" ? (
                    <>
                      <b>Student exists but is not allocated</b>
                      <p><strong>Name:</strong> {studentName} · <strong>USN:</strong> {normalizedLookup} · <strong>Semester:</strong> {studentGroups[normalizedLookup] || importedStudent?.semesterGroup || importedStudent?.sourceSemester || "Not recorded"}</p>
                    </>
                  ) : lookupResult.status === "duplicate" ? (
                    <>
                      <b>Duplicate allocation issue</b>
                      <p>{normalizedLookup} appears {Math.max(matchingAssignments.length, matchingEligible.length)} times. Review the arrangement before relying on this seat lookup.</p>
                      {matchingAssignments.map((assignment, index) => (
                        <p key={`${assignment.seat.roomId}-${assignment.seat.column}-${assignment.seat.bench}-${assignment.seat.position}-${index}`}>
                          {assignment.seat.room} · {assignment.seat.column} · Bench {assignment.seat.bench} · Position {assignment.seat.position}
                        </p>
                      ))}
                    </>
                  ) : (
                    <>
                      <b>Student not found</b>
                      <p>No eligible student has the complete USN “{normalizedLookup}”.</p>
                    </>
                  )}
                </div>
              )}
              {rooms
                .filter((r) => chosen.includes(r.id))
                .map((r) => {
                  const layout = effectiveLayout(r, mixedMode),
                    roomAssignments = assignments.filter(
                      (a) => a.seat.roomId === r.id,
                    ),
                    roomCapacity = layoutCapacity(layout),
                    roomUnused = roomCapacity - roomAssignments.length,
                    roomEligible = JSON.parse(
                      active.studentsJson || "[]",
                    ).filter((u) =>
                      ranges.some(
                        (rule) =>
                          rule.roomId === r.id &&
                          u >= rule.startUsn.toUpperCase() &&
                          u <= rule.endUsn.toUpperCase() &&
                          (!rule.semester || rule.semester === studentGroups[u]),
                      ),
                    ).length,
                    roomA = roomAssignments.filter(
                      (a) => studentGroups[a.usn] === active.semester,
                    ).length,
                    roomB = roomAssignments.filter(
                      (a) => studentGroups[a.usn] === active.semesterB,
                    ).length;
                  return (
                    <section className="panel review-room" data-room-id={r.id} key={r.id}>
                      <div className="print-page-header" aria-hidden="true">
                        <span className="print-page-header-start">{active.name}</span>
                        <span className="print-page-header-center">ISE SeatPlan · 6th Floor</span>
                        <span className="print-page-header-end print-header-date" />
                      </div>
                      <div className="panel-head">
                        <div>
                          <h2>{r.name}</h2>
                          <p>
                            {active.name} · {semestersLabel(active)} ·{" "}
                            {roomAssignments.length} assigned of {roomEligible}{" "}
                            range-eligible · {roomCapacity} seats · {roomUnused}{" "}
                            empty
                            {active.seatingMode === "MIXED"
                              ? ` · ${active.semester}: ${roomA} · ${active.semesterB}: ${roomB}`
                              : ""}
                          </p>
                        </div>
                        <button
                          className="quiet"
                          disabled={!!active.arrangementWarning}
                          onClick={() => printArrangement(r.id)}
                        >
                          Print this room <Printer size={15} />
                        </button>
                      </div>
                      <div
                        className={`seat-grid ${layout.orientation === "ROWS" ? "orientation-rows" : ""}`}
                        style={{ "--cols": layout.columns.length }}
                      >
                        {layout.columns.map((col, ci) => (
                          <div className="seat-column" key={ci}>
                            <div className="column-heading">
                              Column {ci + 1}
                            </div>
                            {col.benches.map((b, bi) => (
                              <div className="bench-row" key={bi}>
                                <span className="bench-label">
                                  Bench {bi + 1}
                                  <small>{bi === 0 ? "front" : "behind"}</small>
                                </span>
                                <div className="positions">
                                  {Array.from(
                                    { length: b.positions },
                                    (_, pi) => {
                                      const position = pi + 1,
                                        blocked = b.blocked.includes(position),
                                        a = assignments.find(
                                          (x) =>
                                            x.seat.roomId === r.id &&
                                            x.seat.column === `C${ci + 1}` &&
                                            x.seat.bench === bi + 1 &&
                                            x.seat.position === position,
                                        );
                                      return (
                                        <button
                                          disabled={blocked}
                                          onClick={() => {
                                            if (selectedStudent && a) {
                                              const picked = assignments.find(
                                                (x) =>
                                                  x.usn === selectedStudent,
                                              );
                                              if (picked) swap(picked, a);
                                              setSelectedStudent("");
                                            } else if (a)
                                              setSelectedStudent(a.usn);
                                          }}
                                          title={
                                            blocked
                                              ? "Blocked position"
                                              : a
                                                ? `${a.usn} · ${studentNames[a.usn] || "Name not available"} · select to move or swap`
                                              : "Available seat"
                                          }
                                          data-seat-usn={a?.usn}
                                          style={a ? semesterSeatStyle(studentGroups[a.usn], Object.values(studentGroups)) : undefined}
                                          className={`seat ${blocked ? "blocked" : a ? "occupied" : "empty-seat"} ${selectedStudent === a?.usn ? "seat-selected" : ""} ${highlightedUsn === a?.usn ? "lookup-hit" : ""}`}
                                          key={pi}
                                        >
                                          {blocked ? (
                                            <span>Blocked</span>
                                          ) : a ? (
                                            <>
                                              <b title={a.usn}>{a.usn}</b>
                                              <span className="seat-name" title={studentNames[a.usn] || "Name not available"}>{studentNames[a.usn] || "Name not available"}</span>
                                              <small className="seat-meta">
                                                {active.seatingMode ===
                                                  "MIXED" && a
                                                  ? studentGroups[a.usn] + " · "
                                                  : ""}
                                                {a.phase === "OVERFLOW"
                                                  ? "Single-semester overflow · "
                                                  : ""}
                                                Pos. {position}
                                              </small>
                                            </>
                                          ) : (
                                            <>
                                              <span>Empty</span>
                                              <small>
                                                {active.seatingMode ===
                                                  "MIXED" && a
                                                  ? studentGroups[a.usn] + " · "
                                                  : ""}
                                                Pos. {position}
                                              </small>
                                            </>
                                          )}
                                        </button>
                                      );
                                    },
                                  )}
                                </div>
                              </div>
                            ))}
                          </div>
                        ))}
                      </div>
                    </section>
                  );
                })}
              <section className="panel usn-list">
                <h2>Student lookup</h2>
                <div className="table-wrap">
                  <table>
                    <thead>
                      <tr>
                        <th>USN</th>
                        <th>Student Name</th>
                        {active.seatingMode === "MIXED" && <th>Semester</th>}
                        {active.seatingMode === "MIXED" && <th>Allocation</th>}
                        <th>Room</th>
                        <th>Column</th>
                        <th>Bench</th>
                        <th>Position</th>
                      </tr>
                    </thead>
                    <tbody>
                      {filtered.map((a) => (
                        <tr key={`${a.usn}-${a.seat.roomId}-${a.seat.column}-${a.seat.bench}-${a.seat.position}`}>
                          <td>
                            <button
                              className="link-button"
                              onClick={() => {
                                setSelectedStudent(a.usn);
                                document
                                  .querySelector(".review-tools")
                                  ?.scrollIntoView({ behavior: "smooth" });
                              }}
                            >
                              {a.usn}
                            </button>
                          </td>
                          <td className="student-name-cell">{studentNames[a.usn] || "Name not available"}</td>
                          {active.seatingMode === "MIXED" && (
                            <td>{studentGroups[a.usn]}</td>
                          )}
                          {active.seatingMode === "MIXED" && (
                            <td>{a.phase === "OVERFLOW" ? "Single-semester overflow" : "Balanced mixed"}</td>
                          )}
                          <td>{a.seat.room}</td>
                          <td>{a.seat.column}</td>
                          <td>{a.seat.bench}</td>
                          <td>{a.seat.position}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </section>
              <div className="sticky-actions">
                {dirty && (
                  <span>
                    <AlertCircle size={16} /> Unsaved changes · generated
                    version is retained until saved
                  </span>
                )}
                <div>
                  {dirty && (
                    <button className="secondary" onClick={discard}>
                      <Undo2 size={16} /> Discard edits
                    </button>
                  )}
                  <button className="primary" onClick={save}>
                    <Save size={16} />{" "}
                    {active.saved
                      ? "Save revised arrangement"
                      : "Save arrangement"}
                  </button>
                </div>
              </div>
            </>
          )}
        </div>
        {toast && (
          <div role="status" className="toast">
            {toast}
          </div>
        )}
      </main>
    </div>
  );
}
export default App;
