// Preserve the column heading alongside each field in the narrow card layout.
export function cellLabel({ column }) {
  return { "--field-label": JSON.stringify(column.label || "") };
}
