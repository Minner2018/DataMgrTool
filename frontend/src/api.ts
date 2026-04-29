import type { ColumnMapping, CustomTypeTemplate, ExcelFileDetail, ExcelFileSummary, JsonOutputMode, JsonPreviewResponse } from './types'

async function parseResponse<T>(response: Response): Promise<T> {
  if (!response.ok) {
    const payload = (await response.json().catch(() => null)) as { message?: string } | null
    throw new Error(payload?.message ?? '请求失败')
  }
  return response.json() as Promise<T>
}

export async function fetchExcelList(): Promise<ExcelFileSummary[]> {
  const response = await fetch('/api/excels')
  return parseResponse<ExcelFileSummary[]>(response)
}

export async function deleteExcel(fileId: string): Promise<void> {
  const response = await fetch(`/api/excels/${fileId}`, {
    method: 'DELETE',
  })
  if (!response.ok) {
    const payload = (await response.json().catch(() => null)) as { message?: string } | null
    throw new Error(payload?.message ?? '删除失败')
  }
}

export async function deleteAllExcels(): Promise<void> {
  const response = await fetch('/api/excels', {
    method: 'DELETE',
  })
  if (!response.ok) {
    const payload = (await response.json().catch(() => null)) as { message?: string } | null
    throw new Error(payload?.message ?? '清除全部数据失败')
  }
}

export async function uploadExcel(file: File): Promise<ExcelFileDetail> {
  const formData = new FormData()
  formData.append('file', file)

  const response = await fetch('/api/excels', {
    method: 'POST',
    body: formData,
  })
  return parseResponse<ExcelFileDetail>(response)
}

export async function fetchExcelDetail(fileId: string, sheetName?: string): Promise<ExcelFileDetail> {
  const params = new URLSearchParams()
  if (sheetName) {
    params.set('sheetName', sheetName)
  }
  const response = await fetch(`/api/excels/${fileId}${params.size ? `?${params.toString()}` : ''}`)
  return parseResponse<ExcelFileDetail>(response)
}

export async function saveMappings(
  fileId: string,
  sheetName: string,
  outputMode: JsonOutputMode,
  objectKeySourceColumn: string,
  mappings: ColumnMapping[],
  customTypes: CustomTypeTemplate[],
): Promise<ExcelFileDetail> {
  const response = await fetch(`/api/excels/${fileId}/mappings`, {
    method: 'PUT',
    headers: {
      'Content-Type': 'application/json',
    },
    body: JSON.stringify({ sheetName, outputMode, objectKeySourceColumn, mappings, customTypes }),
  })
  return parseResponse<ExcelFileDetail>(response)
}

export async function fetchJsonPreview(fileId: string, sheetName?: string): Promise<JsonPreviewResponse> {
  const params = new URLSearchParams()
  if (sheetName) {
    params.set('sheetName', sheetName)
  }
  const response = await fetch(`/api/excels/${fileId}/json-preview${params.size ? `?${params.toString()}` : ''}`)
  return parseResponse<JsonPreviewResponse>(response)
}
