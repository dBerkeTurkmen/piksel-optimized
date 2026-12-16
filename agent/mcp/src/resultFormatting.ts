import { existsSync, readFileSync } from "node:fs";
import { extname } from "node:path";

export const MAXIMUM_TEXT_CHARACTERS = 60_000;
const PRETTY_PRINT_LIMIT_CHARACTERS = 2_000;

export type ResultContent =
  | { type: "text"; text: string }
  | { type: "image"; data: string; mimeType: string };

export type FormattedResult = { content: ResultContent[]; isError: boolean };

export function formatResponseText(bodyText: string): string {
  let text: string = bodyText;
  try {
    const parsed: unknown = JSON.parse(bodyText);
    text = JSON.stringify(parsed, null, bodyText.length <= PRETTY_PRINT_LIMIT_CHARACTERS ? 2 : undefined);
  } catch {
    // Not JSON: pass the body through unchanged.
  }
  if (text.length <= MAXIMUM_TEXT_CHARACTERS) {
    return text;
  }
  return (
    text.slice(0, MAXIMUM_TEXT_CHARACTERS) +
    `\n[truncated: response was ${text.length} characters, only the first ${MAXIMUM_TEXT_CHARACTERS} are shown. ` +
    "Narrow the query (filters, limit, smaller area) and call again.]"
  );
}

export function imageMimeType(imagePath: string): string | undefined {
  switch (extname(imagePath).toLowerCase()) {
    case ".png":
      return "image/png";
    case ".jpg":
    case ".jpeg":
      return "image/jpeg";
    default:
      return undefined;
  }
}

function findImagePath(bodyText: string): string | undefined {
  try {
    const parsed: unknown = JSON.parse(bodyText);
    if (typeof parsed === "object" && parsed !== null && "imagePath" in parsed && typeof parsed.imagePath === "string") {
      return parsed.imagePath;
    }
  } catch {
    // Not JSON: no image.
  }
  return undefined;
}

export function formatClientResponse(status: number, bodyText: string): FormattedResult {
  const content: ResultContent[] = [{ type: "text", text: formatResponseText(bodyText) }];
  const imagePath = findImagePath(bodyText);
  const mimeType = imagePath === undefined ? undefined : imageMimeType(imagePath);
  if (imagePath !== undefined && mimeType !== undefined && existsSync(imagePath)) {
    content.push({ type: "image", data: readFileSync(imagePath).toString("base64"), mimeType });
  }
  return { content, isError: status < 200 || status >= 300 };
}
