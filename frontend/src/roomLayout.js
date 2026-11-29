export function effectivePositions(room, bench, isMixedSemester) {
  const configured = Math.max(0, Number(bench?.positions) || 0);
  if (String(room?.mode || "DEFAULT").toUpperCase() === "DEFAULT") {
    return isMixedSemester && configured === 2 ? 3 : configured;
  }
  return isMixedSemester
    ? configured
    : Math.min(configured, Math.max(0, Number(bench?.singlePositions ?? configured) || 0));
}

export function effectiveLayout(room, isMixedSemester) {
  const saved = JSON.parse(room.layoutJson || '{"columns":[]}');
  const isDefault = String(room.mode || "DEFAULT").toUpperCase() === "DEFAULT";
  return {
    ...saved,
    columns: saved.columns.map((column) => ({
      ...column,
      benches: column.benches.map((bench) => {
        const positions = effectivePositions(room, bench, isMixedSemester);
        return {
          ...bench,
          positions,
          blocked: isDefault
            ? []
            : (bench.blocked || []).filter((position) => position <= positions),
        };
      }),
    })),
  };
}

export function effectiveCapacity(room, isMixedSemester) {
  const active = effectiveLayout(room, isMixedSemester);
  const single = isMixedSemester ? effectiveLayout(room, false) : active;
  return active.columns.reduce(
    (sum, column, columnIndex) =>
      sum +
      column.benches.reduce((count, bench, benchIndex) => {
        const other = single.columns[columnIndex]?.benches[benchIndex];
        const positions = Math.max(bench.positions, other?.positions || 0);
        const blocked = new Set([...(bench.blocked || []), ...(other?.blocked || [])]);
        return count + Array.from({ length: positions }, (_, index) => index + 1)
          .filter((position) => !blocked.has(position)).length;
      }, 0),
    0,
  );
}

export function layoutCapacity(layout) {
  return layout.columns.reduce(
    (sum, column) =>
      sum + column.benches.reduce(
        (count, bench) => count + bench.positions - (bench.blocked || []).length,
        0,
      ),
    0,
  );
}
