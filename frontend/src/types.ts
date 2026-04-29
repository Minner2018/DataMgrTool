export type JsonFieldType = 'STRING' | 'NUMBER' | 'BOOLEAN' | 'ARRAY' | 'KEY_VALUE'
export type FieldType = JsonFieldType | string
export type ArrayElementType = FieldType
export type JsonOutputMode = 'ARRAY' | 'OBJECT'

export interface CustomTypeField {
  fieldName: string
  fieldType: FieldType
  parseExample: string
  arraySeparator: string
  arrayElementParseExample: string
  arrayElementType?: ArrayElementType
}

export interface CustomTypeTemplate {
  typeName: string
  parseExample: string
  fields: CustomTypeField[]
}

export interface SheetSummary {
  sheetName: string
  totalRows: number
  columnCount: number
}

export interface ColumnMapping {
  sourceColumn: string
  customTypeName: string
  targetField: string
  targetType: FieldType
  enabled: boolean
  stripNewlines: boolean
  parseExample: string
  arraySeparator: string
  arrayElementParseExample: string
  arrayElementType?: ArrayElementType
}

export interface ExcelFileSummary {
  id: string
  originalFilename: string
  uploadedAt: string
  sheetName: string
  totalRows: number
  sheetCount: number
}

export interface ExcelFileDetail {
  id: string
  originalFilename: string
  uploadedAt: string
  activeSheetName: string
  totalRows: number
  availableSheets: SheetSummary[]
  columns: string[]
  outputMode: JsonOutputMode
  objectKeySourceColumn?: string
  mappings: ColumnMapping[]
  customTypes: CustomTypeTemplate[]
  sampleRows: Array<Record<string, string>>
}

export interface JsonPreviewResponse {
  fileId: string
  sheetName: string
  totalRecords: number
  previewRecords: unknown
}
