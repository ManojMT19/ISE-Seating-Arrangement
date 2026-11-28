package edu.ise.seatplan;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.mock.web.MockMultipartFile;
import org.junit.jupiter.api.Test;
import java.io.ByteArrayOutputStream;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StudentImportServiceTest {
 private MockMultipartFile workbook()throws Exception {
  try(XSSFWorkbook wb=new XSSFWorkbook();ByteArrayOutputStream out=new ByteArrayOutputStream()){
   var one=wb.createSheet("USNs");one.createRow(0).createCell(0).setCellValue("USN");one.createRow(1).createCell(0).setCellValue("000ABC001");one.createRow(2).createCell(0).setCellValue("1BI24IS002");
   var two=wb.createSheet("5th Semester");two.createRow(0).createCell(0).setCellValue("USN");two.createRow(1).createCell(0).setCellValue("1BI25IS001");
   wb.write(out);return new MockMultipartFile("file","students.xlsx","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",out.toByteArray());
  }
 }
 @Test void readsTextUsnsAcrossSheetsAndSurfacesMissingSemesterMapping()throws Exception {
  var result=new StudentImportService().preview(workbook(),-1,-1,-1,true);var sheets=(List<Map<String,Object>>)result.get("sheets");assertEquals(2,sheets.size());
  var first=(List<ImportRow>)sheets.get(0).get("rows");assertEquals("000ABC001",first.get(0).usn());assertEquals("USNs",first.get(0).sheetName());assertEquals("",first.get(0).sourceSemester());assertEquals(false,sheets.get(0).get("hasSemesterColumn"));
  var second=(List<ImportRow>)sheets.get(1).get("rows");assertEquals("1BI25IS001",second.get(0).usn());assertEquals("5th Semester",second.get(0).sheetName());assertEquals("",second.get(0).sourceSemester());
 }
 @Test void detectsSemesterColumnAndReadsItsStudentLabels()throws Exception {
  MockMultipartFile file;try(XSSFWorkbook wb=new XSSFWorkbook();ByteArrayOutputStream out=new ByteArrayOutputStream()){
   var sheet=wb.createSheet("Students");var header=sheet.createRow(0);header.createCell(0).setCellValue("USN");header.createCell(1).setCellValue("Semester");header.createCell(2).setCellValue("Student Name");var row=sheet.createRow(1);row.createCell(0).setCellValue("001BI24IS001");row.createCell(1).setCellValue("3rd Semester");row.createCell(2).setCellValue("Example Student");wb.write(out);file=new MockMultipartFile("file","students.xlsx","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",out.toByteArray());
  }
  var sheets=(List<Map<String,Object>>)new StudentImportService().preview(file,-1,-1,-1,true).get("sheets");var sheet=sheets.get(0);assertEquals(true,sheet.get("hasSemesterColumn"));var rows=(List<ImportRow>)sheet.get("rows");assertEquals("001BI24IS001",rows.get(0).usn());assertEquals("3rd Semester",rows.get(0).sourceSemester());assertEquals("Example Student",rows.get(0).name());
 }
 @Test void readsNamesFromNormalizedHeadersAndAllowsMissingNamesOrNameColumn()throws Exception {
  MockMultipartFile file;try(XSSFWorkbook wb=new XSSFWorkbook();ByteArrayOutputStream out=new ByteArrayOutputStream()){
   var sheet=wb.createSheet("Students");var header=sheet.createRow(0);header.createCell(0).setCellValue(" USN ");header.createCell(1).setCellValue("  sTuDeNt   NaMe  ");
   sheet.createRow(1).createCell(0).setCellValue("1BI24IS001");sheet.getRow(1).createCell(1).setCellValue("Name One");
   sheet.createRow(2).createCell(0).setCellValue("1BI24IS002");sheet.getRow(2).createCell(1).setCellValue("   ");wb.write(out);
   file=new MockMultipartFile("file","students.xlsx","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",out.toByteArray());
  }
  var sheet=(Map<String,Object>)((List<?>)new StudentImportService().preview(file,-1,-1,-1,true).get("sheets")).get(0);
  var rows=(List<ImportRow>)sheet.get("rows");assertEquals("VALID",rows.get(0).status());assertEquals("Name One",rows.get(0).name());
  assertEquals("VALID",rows.get(1).status());assertEquals("",rows.get(1).name());
  MockMultipartFile noName;try(XSSFWorkbook wb=new XSSFWorkbook();ByteArrayOutputStream out=new ByteArrayOutputStream()){
   var onlyUsn=wb.createSheet("Students");onlyUsn.createRow(0).createCell(0).setCellValue("USN");onlyUsn.createRow(1).createCell(0).setCellValue("1BI24IS003");wb.write(out);
   noName=new MockMultipartFile("file","students.xlsx","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",out.toByteArray());
  }
  var missing=(List<ImportRow>)((Map<String,Object>)((List<?>)new StudentImportService().preview(noName,-1,-1,-1,true).get("sheets")).get(0)).get("rows");
 assertEquals("VALID",missing.get(0).status());assertEquals("",missing.get(0).name());
 }
 @Test void validatedStudentRowsKeepEachNameAttachedToItsUsn()throws Exception {
  RoomRepository rooms=mock(RoomRepository.class);ExamRepository exams=mock(ExamRepository.class);Exam exam=new Exam();exam.id=9L;
  when(exams.findById(9L)).thenReturn(Optional.of(exam));when(exams.save(any())).thenAnswer(call->call.getArgument(0));
  List<Map<String,Object>> imported=List.of(Map.of("usn","1BI24IS001","name","Student One","status","VALID"),
    Map.of("usn","1BI24IS002","name","","status","VALID"));
  Map<String,Object> body=new HashMap<>();body.put("students",List.of("1BI24IS001","1BI24IS002"));body.put("imported",imported);body.put("excluded",List.of());body.put("groups",Map.of());
  Exam saved=new ApiController(rooms,exams,new AllocationService(rooms,exams),new StudentImportService()).students(9L,body);
  List<Map<String,Object>> stored=Json.read(saved.importedJson,new com.fasterxml.jackson.core.type.TypeReference<>(){});
  assertEquals("1BI24IS001",stored.get(0).get("usn"));assertEquals("Student One",stored.get(0).get("name"));
  assertEquals("1BI24IS002",stored.get(1).get("usn"));assertEquals("",stored.get(1).get("name"));
 }
 @Test void flagsBlankMalformedAndCrossSheetDuplicateRows()throws Exception {
  MockMultipartFile file;try(XSSFWorkbook wb=new XSSFWorkbook();ByteArrayOutputStream out=new ByteArrayOutputStream()){
   var first=wb.createSheet("First");first.createRow(0).createCell(0).setCellValue("USN");first.createRow(1).createCell(0).setCellValue("1BI24IS001");first.createRow(2).createCell(0).setCellValue("");first.createRow(3).createCell(0).setCellValue("bad!");
   var second=wb.createSheet("Second");second.createRow(0).createCell(0).setCellValue("USN");second.createRow(1).createCell(0).setCellValue("1BI24IS001");wb.write(out);file=new MockMultipartFile("file","students.xlsx","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",out.toByteArray());
  }
  var sheets=(List<Map<String,Object>>)new StudentImportService().preview(file,-1,-1,-1,true).get("sheets");var first=(List<ImportRow>)sheets.get(0).get("rows");var second=(List<ImportRow>)sheets.get(1).get("rows");assertEquals("VALID",first.get(0).status());assertEquals("INVALID",first.get(1).status());assertEquals("INVALID",first.get(2).status());assertEquals("DUPLICATE",second.get(0).status());
 }
}
