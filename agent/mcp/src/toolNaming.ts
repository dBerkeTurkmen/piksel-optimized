export function routePathToToolName(routePath: string): string {
  return routePath.replace(/^\/+/, "").replace(/[/-]/g, "_");
}
