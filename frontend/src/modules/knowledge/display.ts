/** AC-24：缺失值如实展示，不得伪造 0 或暗示已确认；不改变既有排序。 */
export function formatConfidence(value: number | null | undefined): string {
  if (value === null || value === undefined) {
    return '未提供';
  }
  return value.toFixed(2);
}

export function formatStatus(status: string): string {
  if (status === 'pending') {
    return '待确认';
  }
  if (status === 'active') {
    return '已生效';
  }
  return status;
}

export function formatEvidence(evidence: Record<string, unknown> | null | undefined): string {
  if (!evidence || Object.keys(evidence).length === 0) {
    return '无依据快照';
  }
  return JSON.stringify(evidence);
}
