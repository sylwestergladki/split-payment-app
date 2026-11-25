
import { apiClient } from "@/api/apiClient";

export interface MemberBalance {
  userId: string;
  balance: number;
}

export interface Settlement {
  id: string;
  groupId: string;
  fromUserId: string;
  toUserId: string;
  amount: number;
  createdAt: string;
}

export interface RecordSettlementRequest {
  toUserId: string;
  amount: number;
}

export async function getGroupBalances(
  groupId: string
): Promise<MemberBalance[]> {
  return apiClient<MemberBalance[]>(
    `/groups/${groupId}/balances`
  );
}

export async function getGroupSettlements(
  groupId: string
): Promise<Settlement[]> {
  return apiClient<Settlement[]>(
    `/groups/${groupId}/settlements`
  );
}

export async function recordSettlement(
  groupId: string,
  toUserId: string,
  amount: number
): Promise<Settlement> {
  return apiClient<Settlement>(
    `/groups/${groupId}/settlements`,
    {
      method: "POST",
      body: JSON.stringify({
        toUserId,
        amount,
      } satisfies RecordSettlementRequest),
    }
  );
}

export interface SettlementSuggestion {
  fromUserId: string;
  toUserId: string;
  amount: number;
}

export async function getGroupSettlementSuggestions(
  groupId: string,
): Promise<SettlementSuggestion[]> {
  return apiClient<SettlementSuggestion[]>(
    `/groups/${groupId}/settlements/suggestions`,
  );
}
