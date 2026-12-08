
import { keycloak } from "@/auth/keycloak";

export interface ApiProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
}

export class ApiError extends Error {
  public readonly status: number;
  public readonly problem?: ApiProblemDetail;

  constructor(
    status: number,
    message: string,
    problem?: ApiProblemDetail
  ) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.problem = problem;
  }
}

export async function apiClient<T>(
  path: string,
  options: RequestInit = {}
): Promise<T> {
  if (!keycloak.authenticated) {
    throw new Error("Użytkownik nie jest zalogowany");
  }

  await keycloak.updateToken(30);

  const headers = new Headers(options.headers);

  if (!keycloak.token) {
    throw new Error("Brak tokenu dostępu");
  }

  headers.set("Authorization", `Bearer ${keycloak.token}`);

  if (options.body && !(options.body instanceof FormData)) {
    headers.set("Content-Type", "application/json");
  }

  const response = await fetch(`/api${path}`, {
    ...options,
    headers,
  });

  if (!response.ok) {
    let problem: ApiProblemDetail | undefined;

    try {
      const contentType = response.headers.get("Content-Type");

      if (contentType?.includes("json")) {
        const data = await response.json();

        if (data && typeof data === "object" && !Array.isArray(data)) {
          problem = data as ApiProblemDetail;
        }
      }
    } catch {
      problem = undefined;
    }

    throw new ApiError(
      response.status,
      `Błąd API: ${response.status}`,
      problem
    );
  }

  if (response.status === 204) {
    return undefined as T;
  }

  return (await response.json()) as T;
}
