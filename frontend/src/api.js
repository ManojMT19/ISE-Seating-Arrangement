import { suggestionRequestBody } from "./suggestionOffset";

const API_BASE_URL = (import.meta.env.VITE_API_URL || "http://localhost:8080/api").replace(/\/+$/, "");
const endpoint = (path) => `${API_BASE_URL}${path}`;
async function request(path, options = {}) {
  const r = await fetch(endpoint(path), options);
  const data = await r.json().catch(() => ({}));
  if (!r.ok) throw new Error(data.error || `Request failed (${r.status})`);
  return data;
}
export const api = {
  rooms: () => request("/rooms"),
  samples: () => request("/rooms/sample", { method: "POST" }),
  exams: () => request("/exams"),
  exam: (id) => request(`/exams/${id}`),
  deleteExam: (id) => request(`/exams/${id}`, { method: "DELETE" }),
  deleteRoom: (id) => request(`/rooms/${id}`, { method: "DELETE" }),
  create: (x) =>
    request("/exams", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(x),
    }),
  room: (x, id) =>
    request(id ? `/rooms/${id}` : "/rooms", {
      method: id ? "PUT" : "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(x),
    }),
  upload: (
    id,
    file,
    col = -1,
    detect = true,
    sheetIndex = -1,
    semesterColumn = -1,
  ) => {
    const f = new FormData();
    f.append("file", file);
    f.append("column", col);
    f.append("detect", detect);
    f.append("sheetIndex", sheetIndex);
    f.append("semesterColumn", semesterColumn);
    return request(`/exams/${id}/import`, { method: "POST", body: f });
  },
  students: (id, students, excluded, imported, groups = {}) =>
    request(`/exams/${id}/students`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ students, excluded, imported, groups }),
    }),
  selectRooms: (id, roomIds) =>
    request(`/exams/${id}/rooms`, {
      method: "PUT",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ roomIds }),
    }),
  suggestRanges: (id, shiftOffset = 0) =>
    request(`/exams/${id}/suggest-ranges`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: suggestionRequestBody(shiftOffset),
    }),
  setRanges: (id, ranges) =>
    request(`/exams/${id}/ranges`, {
      method: "PUT",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ ranges }),
    }),
  generate: (id, replace = false, studentOrder = null) =>
    request(`/exams/${id}/generate?replace=${replace}`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(studentOrder ? { studentOrder } : {}),
    }),
  assign: (id, assignments) =>
    request(`/exams/${id}/assignments`, {
      method: "PUT",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ assignments }),
    }),
  save: (id) => request(`/exams/${id}/save`, { method: "POST" }),
  discard: (id) => request(`/exams/${id}/discard`, { method: "POST" }),
};
