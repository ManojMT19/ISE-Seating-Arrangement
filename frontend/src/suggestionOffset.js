export function suggestionOffsetContext(exam) {
  let usns = [];
  try {
    usns = JSON.parse(exam?.studentsJson || "[]")
      .map((usn) => String(usn).trim().toUpperCase())
      .sort();
  } catch {
    usns = [];
  }
  const roster = JSON.stringify(usns);
  let hash = 14695981039346656037n;
  for (let i = 0; i < roster.length; i++) {
    hash = BigInt.asUintN(64, (hash ^ BigInt(roster.charCodeAt(i))) * 1099511628211n);
  }
  return `ise-seatplan:suggestion-offset:${exam?.id ?? "none"}:${usns.length}:${hash.toString(36)}`;
}

export function createSuggestionOffsetStore(storage) {
  const offsets = new Map();

  return {
    read(exam) {
      const key = suggestionOffsetContext(exam);
      if (offsets.has(key)) return { key, value: offsets.get(key) };

      let value = 0;
      try {
        const stored = storage?.getItem(key);
        if (stored !== null && stored !== undefined && Number.isInteger(Number(stored)) && Number(stored) >= 0)
          value = Number(stored);
      } catch {
        // The in-memory store remains available if browser storage is unavailable.
      }
      offsets.set(key, value);
      return { key, value };
    },

    write(key, value) {
      offsets.set(key, value);
      try {
        storage?.setItem(key, String(value));
      } catch {
        // The in-memory store remains available if browser storage is unavailable.
      }
    },
  };
}

export function suggestionRequestBody(shiftOffset) {
  return JSON.stringify({ shiftOffset });
}
