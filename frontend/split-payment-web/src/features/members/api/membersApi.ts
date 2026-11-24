import { apiClient } from "@/api/apiClient";

export interface AddGroupMemberRequest {
  userId: string;
}

export async function addGroupMember(
  groupId: string,
  request: AddGroupMemberRequest
): Promise<void> {
  await apiClient<void>(
    `/groups/${groupId}/members`,
    {
      method: "POST",
      body: JSON.stringify(request),
    }
  );
}
