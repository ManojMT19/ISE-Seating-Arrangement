package edu.ise.seatplan;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AllocationServiceTest {
 RoomRepository roomRepo=mock(RoomRepository.class); ExamRepository examRepo=mock(ExamRepository.class);
 Room room(Layout layout)throws Exception {Room r=new Room();r.id=1L;r.name="612 (Lab)";r.layoutJson=Json.write(layout);return r;}
 @Test void unevenLayoutCapacityExcludesBlockedPositions()throws Exception {
  Layout l=new Layout(List.of(new Column(List.of(new Bench(2,List.of()),new Bench(1,List.of(1)))),new Column(List.of(new Bench(1,List.of())))));
  Room special=room(l);special.mode="SPECIAL";when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(special));assertEquals(3,new AllocationService(roomRepo,examRepo).seats(List.of(1L)).size());
 }
 @Test void sequentialStudentsSitBehindEachOtherBeforeSideBySidePositions()throws Exception {
  Layout l=new Layout(List.of(new Column(List.of(new Bench(2,List.of()),new Bench(2,List.of())))));
  when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(room(l)));
  var result=new AllocationService(roomRepo,examRepo).generateByRanges(List.of("1BI24IS001","1BI24IS002","1BI24IS003","1BI24IS004"),List.of(1L),List.of(new RoomRange(1L,"1BI24IS001","1BI24IS004")));
  assertEquals(new Seat(1L,"612 (Lab)","C1",1,1),result.get(0).seat());
  assertEquals(new Seat(1L,"612 (Lab)","C1",2,1),result.get(1).seat());
  assertEquals(new Seat(1L,"612 (Lab)","C1",1,2),result.get(2).seat());
  assertEquals(new Seat(1L,"612 (Lab)","C1",2,2),result.get(3).seat());
 } @Test void rangeRulesKeepStudentsInTheirSpecifiedRoomAndSortWithinRange()throws Exception {
  Layout l=new Layout(List.of(new Column(List.of(new Bench(2,List.of()),new Bench(1,List.of())))));
  Room a=room(l),b=room(l);a.name="603";b.id=2L;b.name="605";when(roomRepo.findAllById(List.of(1L,2L))).thenReturn(List.of(a,b));
  var service=new AllocationService(roomRepo,examRepo);List<String> eligible=List.of("1BI24IS003","1BI24IS001","1BI24IS002");
  var result=service.generateByRanges(eligible,List.of(1L,2L),List.of(new RoomRange(1L,"1BI24IS001","1BI24IS002"),new RoomRange(2L,"1BI24IS003","1BI24IS003")));service.validate(result,eligible,List.of(1L,2L));
  assertEquals(List.of("1BI24IS001","1BI24IS002"),result.stream().filter(x->x.seat().roomId().equals(1L)).map(Assignment::usn).toList());assertEquals("1BI24IS003",result.stream().filter(x->x.seat().roomId().equals(2L)).findFirst().orElseThrow().usn());
 }
 @Test void fillsSelectedRoomsInOrderAndNeverMovesStudentsOutsideTheirRanges()throws Exception {
  Layout twoSeats=new Layout(List.of(new Column(List.of(new Bench(2,List.of())))));Room first=room(twoSeats),second=room(twoSeats);first.name="603";second.id=2L;second.name="605";when(roomRepo.findAllById(List.of(1L,2L))).thenReturn(List.of(first,second));
  List<String> eligible=List.of("1BI24IS004","1BI24IS001","1BI24IS003","1BI24IS002");List<RoomRange> ranges=List.of(new RoomRange(1L,"1BI24IS001","1BI24IS002"),new RoomRange(2L,"1BI24IS003","1BI24IS004"));var service=new AllocationService(roomRepo,examRepo);var result=service.generateByRanges(eligible,List.of(1L,2L),ranges);service.validateRanges(result,ranges);
  assertEquals(List.of("1BI24IS001","1BI24IS002"),result.stream().filter(a->a.seat().roomId()==1L).map(Assignment::usn).toList());assertEquals(List.of("1BI24IS003","1BI24IS004"),result.stream().filter(a->a.seat().roomId()==2L).map(Assignment::usn).toList());assertEquals(List.of(1L,1L,2L,2L),result.stream().map(a->a.seat().roomId()).toList());
  assertThrows(IllegalArgumentException.class,()->service.validateRanges(List.of(new Assignment("1BI24IS001",new Seat(2L,"605","C1",1,1))),ranges));
 }
 @Test void roomFirstPackingKeepsAllEligibleStudentsInTheFirstRoomThatFitsThem()throws Exception {
  Layout fourSeats=new Layout(List.of(new Column(List.of(new Bench(2,List.of()),new Bench(2,List.of())))));Room first=room(fourSeats),second=room(fourSeats);first.name="603";second.id=2L;second.name="605";when(roomRepo.findAllById(List.of(1L,2L))).thenReturn(List.of(first,second));List<String> students=List.of("1BI24IS001","1BI24IS002","1BI24IS003","1BI24IS004");var result=new AllocationService(roomRepo,examRepo).generateByRanges(students,List.of(1L,2L),List.of(new RoomRange(1L,"1BI24IS001","1BI24IS004")));assertEquals(4,result.size());assertTrue(result.stream().allMatch(a->a.seat().roomId()==1L));assertTrue(result.stream().map(a->a.seat().bench()).toList().containsAll(List.of(1,2)));
 }
 @Test void suggestedRangesUseActualImportedUsnsAcrossCohortJump()throws Exception {
  Layout oneSeat=new Layout(List.of(new Column(List.of(new Bench(1,List.of())))));
  Room a=room(oneSeat),b=room(oneSeat);a.mode="SPECIAL";b.mode="SPECIAL";a.name="603";b.id=2L;b.name="605";when(roomRepo.findAllById(List.of(1L,2L))).thenReturn(List.of(a,b));
  var suggestion=new AllocationService(roomRepo,examRepo).suggestRanges(List.of("1BI25IS413","1BI24IS208"),List.of(1L,2L));
  List<RoomRange> ranges=(List<RoomRange>)suggestion.get("ranges");
  assertEquals(Set.of("1BI24IS208","1BI25IS413"),ranges.stream().map(RoomRange::startUsn).collect(java.util.stream.Collectors.toSet()));
  assertTrue(ranges.stream().allMatch(r->r.startUsn().equals(r.endUsn())));
  assertEquals(0,suggestion.get("unassigned"));
 }
 @Test void suggestedRangesFillRoomsSequentiallyAndDeterministically()throws Exception {
  Layout tenSeats=new Layout(List.of(new Column(List.of(new Bench(2,List.of()),new Bench(2,List.of()),new Bench(2,List.of()),new Bench(2,List.of()),new Bench(2,List.of())))));
  Room a=room(tenSeats),b=room(tenSeats);a.name="603";b.id=2L;b.name="605";when(roomRepo.findAllById(List.of(1L,2L))).thenReturn(List.of(a,b));
  List<String> students=new ArrayList<>();for(int i=1;i<=16;i++)students.add("1BI24IS"+String.format("%03d",i));for(int i=400;i<=403;i++)students.add("1BI25IS"+i);
  var service=new AllocationService(roomRepo,examRepo);var first=service.suggestRanges(students,List.of(1L,2L));List<RoomRange> ranges=(List<RoomRange>)first.get("ranges");
  var assignments=service.generateByRanges(students,List.of(1L,2L),ranges);service.validate(assignments,students,List.of(1L,2L));
  assertEquals(10,assignments.stream().filter(x->x.seat().roomId().equals(1L)).count());
  assertEquals(10,assignments.stream().filter(x->x.seat().roomId().equals(2L)).count());
  assertEquals("1BI24IS001",ranges.get(0).startUsn());assertEquals("1BI24IS010",ranges.get(0).endUsn());
  assertEquals("1BI24IS011",ranges.get(1).startUsn());assertEquals("1BI25IS403",ranges.get(1).endUsn());
  var second=service.suggestRanges(students,List.of(1L,2L),1);assertNotEquals(ranges,second.get("ranges"));
  assertEquals("1BI24IS001",((List<String>)second.get("studentOrder")).get(0));
 }
 @Test void manualRoomRangesArePreservedAndPreviewAllocationFollowsThem()throws Exception {
  Layout oneSeat=new Layout(List.of(new Column(List.of(new Bench(1,List.of())))));
  Room first=room(oneSeat),second=room(oneSeat);second.id=2L;first.name="603";second.name="605";
  when(roomRepo.findAllById(List.of(1L,2L))).thenReturn(List.of(first,second));
  Exam exam=new Exam();exam.id=88L;exam.studentsJson=Json.write(List.of("1BI24IS001","1BI24IS002"));exam.roomIdsJson=Json.write(List.of(1L,2L));
  when(examRepo.findById(88L)).thenReturn(Optional.of(exam));when(examRepo.save(any())).thenAnswer(call->call.getArgument(0));
  List<RoomRange> manual=List.of(new RoomRange(1L,"1BI24IS002","1BI24IS002"),new RoomRange(2L,"1BI24IS001","1BI24IS001"));
  ApiController controller=new ApiController(roomRepo,examRepo,new AllocationService(roomRepo,examRepo),new StudentImportService());
  controller.ranges(88L,Map.of("ranges",manual));Map<String,Object> preview=controller.generate(88L,false,null);
  assertEquals(manual,Json.read(exam.rangeRulesJson,new com.fasterxml.jackson.core.type.TypeReference<List<RoomRange>>(){}));
  List<Assignment> assignments=(List<Assignment>)preview.get("assignments");
  assertEquals("1BI24IS002",assignments.stream().filter(a->a.seat().roomId().equals(1L)).findFirst().orElseThrow().usn());
  assertEquals("1BI24IS001",assignments.stream().filter(a->a.seat().roomId().equals(2L)).findFirst().orElseThrow().usn());
 }
 @Test void suggestedRangesUseUsableCapacitiesAndLeaveNoRoomGap()throws Exception {
  Room first=room(new Layout(List.of(new Column(List.of(new Bench(3,List.of(2)),new Bench(2,List.of()))))));
  Room second=room(new Layout(List.of(new Column(List.of(new Bench(2,List.of()))))));first.mode="SPECIAL";second.mode="SPECIAL";first.name="603";second.id=2L;second.name="605";
  when(roomRepo.findAllById(List.of(1L,2L))).thenReturn(List.of(first,second));
  List<String> students=java.util.stream.IntStream.rangeClosed(1,6).mapToObj(i->"1BI24IS"+String.format("%03d",i)).toList();
  var ranges=(List<RoomRange>)new AllocationService(roomRepo,examRepo).suggestRanges(students,List.of(1L,2L)).get("ranges");
  assertEquals(List.of(new RoomRange(1L,students.get(0),students.get(3)),new RoomRange(2L,students.get(4),students.get(5))),ranges);
 }
 @Test void repeatedSuggestionsAdvanceCircularOffsetAndPhysicalOrderWithoutLoss()throws Exception {
  Layout fiveSeats=new Layout(List.of(new Column(java.util.stream.IntStream.range(0,5).mapToObj(i->new Bench(1,List.of())).toList())));
  List<Long> ids=List.of(1L,2L,3L);List<Room> selected=new ArrayList<>();
  for(int i=0;i<ids.size();i++){Room room=room(fiveSeats);room.id=ids.get(i);room.name="Room "+ids.get(i);room.mode="SPECIAL";selected.add(room);}
  when(roomRepo.findAllById(ids)).thenReturn(selected);
  List<String> usns=java.util.stream.IntStream.rangeClosed(1,15).mapToObj(i->"1BI24IS"+String.format("%03d",i)).toList();
  AllocationService service=new AllocationService(roomRepo,examRepo);int offset=0;
  for(int round=0;round<3;round++){
   Map<String,Object> suggestion=service.suggestRanges(usns,ids,offset);
   List<String> order=(List<String>)suggestion.get("studentOrder");List<RoomRange> ranges=(List<RoomRange>)suggestion.get("ranges");
   assertEquals(15,suggestion.get("assigned"));assertEquals(0,suggestion.get("unassigned"));assertEquals(15,new HashSet<>(order).size());
   List<Assignment> assignments=service.generateByRanges(usns,ids,ranges,Map.of(),"SINGLE","B_A_B","","",order);
   for(int roomIndex=0;roomIndex<3;roomIndex++){
    Long roomId=ids.get(roomIndex);List<String> placed=assignments.stream().filter(a->a.seat().roomId().equals(roomId)).sorted(Comparator.comparingInt(a->a.seat().bench())).map(Assignment::usn).toList();
    int serialBlock=Math.floorMod(roomIndex-round,3);
    assertEquals(order.subList(serialBlock*5,serialBlock*5+5),placed);
   }
   assertEquals(15,assignments.stream().map(Assignment::usn).distinct().count());
   if(round==0)assertEquals(0,suggestion.get("shiftOffset"));
   assertEquals(usns.get(0),order.get(0));
   if(round==0)assertEquals(new RoomRange(1L,usns.get(0),usns.get(4)),ranges.get(0));
   if(round==1)assertEquals(new RoomRange(2L,usns.get(0),usns.get(4)),ranges.get(0));
   if(round==2)assertEquals(new RoomRange(3L,usns.get(0),usns.get(4)),ranges.get(0));
   offset=(Integer)suggestion.get("nextOffset");
  }
 }
 @Test void mixedSemesterPatternFillsTriplesThenPlacesRemainingStudentsNormally()throws Exception {
  Layout l=new Layout(List.of(new Column(java.util.stream.IntStream.range(0,4).mapToObj(i->new Bench(3,List.of())).toList())));when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(room(l)));
  List<String> students=List.of("1BI24IS001","1BI24IS002","1BI24IS003","1BI24IS004","1BI25IS001","1BI25IS002");Map<String,String> groups=Map.of("1BI24IS001","3rd Semester","1BI24IS002","3rd Semester","1BI24IS003","3rd Semester","1BI24IS004","3rd Semester","1BI25IS001","5th Semester","1BI25IS002","5th Semester");
  var service=new AllocationService(roomRepo,examRepo);var ranges=List.of(new RoomRange(1L,"1BI24IS001","1BI25IS002"));var result=service.generateByRanges(students,List.of(1L),ranges,groups,"MIXED","B_A_B","3rd Semester","5th Semester");service.validate(result,students,List.of(1L),true);
  service.validateMixedPairing(result,groups,List.of(1L));
  assertEquals(2,result.stream().filter(x->"OVERFLOW".equals(x.phase())).count());assertEquals(4,result.stream().filter(x->"MIXED".equals(x.phase())).count());service.validateMixedPairing(result,groups,List.of(1L));
 var reverse=service.generateByRanges(students,List.of(1L),ranges,groups,"MIXED","A_B_A","3rd Semester","5th Semester");service.validateMixedPairing(reverse,groups,List.of(1L));
 }
 @Test void mixedSemesterCircularShiftKeepsPairingConstraintsAndAllStudents()throws Exception {
  Room room=room(new Layout(List.of(new Column(java.util.stream.IntStream.range(0,4).mapToObj(i->new Bench(2,List.of())).toList()))));room.mode="SPECIAL";
  when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(room));List<String> students=new ArrayList<>();Map<String,String> groups=new HashMap<>();
  for(int i=1;i<=4;i++){String usn="1BI24IS"+String.format("%03d",i);students.add(usn);groups.put(usn,"3rd Semester");}
  for(int i=1;i<=4;i++){String usn="1BI25IS"+String.format("%03d",i);students.add(usn);groups.put(usn,"5th Semester");}
  AllocationService service=new AllocationService(roomRepo,examRepo);Map<String,Object> suggestion=service.suggestMixedRanges(students,List.of(1L),groups,"3rd Semester","5th Semester","A_B_A",2);
  List<String> order=(List<String>)suggestion.get("studentOrder");List<RoomRange> ranges=(List<RoomRange>)suggestion.get("ranges");
  assertEquals(students.get(0),order.get(0));assertEquals(8,suggestion.get("assigned"));assertEquals(8,new HashSet<>(order).size());
  List<Assignment> assignments=service.generateByRanges(students,List.of(1L),ranges,groups,"MIXED","A_B_A","3rd Semester","5th Semester",order);
  service.validate(assignments,students,List.of(1L),true);service.validateMixedPairing(assignments,groups,List.of(1L));
  assertEquals(Set.copyOf(students),assignments.stream().map(Assignment::usn).collect(java.util.stream.Collectors.toSet()));
 }
 @Test void mixedDefaultRoomUsesThreeEffectivePositionsWithoutChangingSavedLayout()throws Exception {
  Room defaultRoom=room(new Layout(List.of(new Column(List.of(new Bench(4,List.of()),new Bench(4,List.of()))))));defaultRoom.mode="DEFAULT";when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(defaultRoom));
  var service=new AllocationService(roomRepo,examRepo);assertEquals(8,service.seats(List.of(1L)).size());assertEquals(8,service.seats(List.of(1L),true).size());assertEquals(4,Json.layout(defaultRoom.layoutJson).columns().get(0).benches().get(0).positions());
  List<String> students=List.of("1BI24IS001","1BI24IS002","1BI25IS001");Map<String,String> groups=Map.of(students.get(0),"3rd Semester",students.get(1),"3rd Semester",students.get(2),"5th Semester");
  var result=service.generateByRanges(students,List.of(1L),List.of(new RoomRange(1L,"1BI24IS001","1BI25IS001")),groups,"MIXED","A_B_A","3rd Semester","5th Semester");service.validate(result,students,List.of(1L),true);assertEquals(3,result.size());assertEquals(2,result.stream().filter(x->"MIXED".equals(x.phase())).count());assertEquals(1,result.stream().filter(x->"OVERFLOW".equals(x.phase())).count());
 }
 @Test void regularRoomExpandsSavedTwoPositionBenchesOnlyInMixedMode()throws Exception {
  Room room=room(new Layout(List.of(new Column(java.util.stream.IntStream.range(0,4).mapToObj(i->new Bench(2,List.of())).toList()))));room.mode="DEFAULT";when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(room));
  AllocationService service=new AllocationService(roomRepo,examRepo);assertEquals(8,service.seats(List.of(1L),false).size());assertEquals(12,service.seats(List.of(1L),true).size());
  assertTrue(service.seats(List.of(1L),true).stream().allMatch(seat->seat.position()<=3));
 }
 @Test void columnWiseDefaultLayoutUsesConfiguredPositionsForBothExamModes()throws Exception {
  Layout layout=new Layout(List.of(new Column(List.of(new Bench(1,List.of()),new Bench(3,List.of(2))))),"COLUMNS",true);
  Room configured=room(layout);configured.mode="DEFAULT";when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(configured));
  AllocationService service=new AllocationService(roomRepo,examRepo);
  assertEquals(4,service.seats(List.of(1L),false).size());
  assertEquals(4,service.seats(List.of(1L),true).size());
 }
 @Test void mixedSpecialRoomKeepsItsConfiguredCapacityAndBlockedSeats()throws Exception {
  Room special=room(new Layout(List.of(new Column(List.of(new Bench(3,List.of(3)),new Bench(1,List.of()))))));special.mode="SPECIAL";when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(special));var service=new AllocationService(roomRepo,examRepo);assertEquals(3,service.seats(List.of(1L),true).size());assertEquals(2,service.seats(List.of(1L),true).stream().filter(s->s.bench()==1).count());
 }
 @Test void room612UsesIndependentSingleAndMixedPerBenchProfiles()throws Exception {
  List<Column> columns=List.of(new Column(java.util.stream.IntStream.range(0,5).mapToObj(i->new Bench(3,List.of(),2)).toList()),new Column(java.util.stream.IntStream.range(0,5).mapToObj(i->new Bench(2,List.of(),1)).toList()),new Column(java.util.stream.IntStream.range(0,5).mapToObj(i->new Bench(3,List.of(),2)).toList()));Room lab=room(new Layout(columns));lab.mode="SPECIAL";when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(lab));var service=new AllocationService(roomRepo,examRepo);
  assertEquals(25,service.seats(List.of(1L),false).size());assertEquals(40,service.seats(List.of(1L),true).size());assertEquals(2,service.effectiveLayout(lab,false).columns().get(0).benches().get(0).positions());assertEquals(1,service.effectiveLayout(lab,false).columns().get(1).benches().get(0).positions());assertEquals(3,service.effectiveLayout(lab,true).columns().get(0).benches().get(0).positions());assertEquals(2,service.effectiveLayout(lab,true).columns().get(1).benches().get(0).positions());
 }
 @Test void mixedSpecialTwoPositionBenchPlacesBothSemestersSideBySide()throws Exception {
  Room lab=room(new Layout(List.of(new Column(List.of(new Bench(2,List.of(),1))))));lab.mode="SPECIAL";when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(lab));List<String> students=List.of("1BI24IS001","1BI25IS001");Map<String,String> groups=Map.of(students.get(0),"3rd Semester",students.get(1),"5th Semester");var service=new AllocationService(roomRepo,examRepo);var result=service.generateByRanges(students,List.of(1L),List.of(new RoomRange(1L,"1BI24IS001","1BI25IS001")),groups,"MIXED","B_A_B","3rd Semester","5th Semester");service.validate(result,students,List.of(1L),true);assertEquals(2,result.size());assertTrue(result.stream().allMatch(a->a.seat().bench()==1));assertEquals(Set.of(1,2),result.stream().map(a->a.seat().position()).collect(java.util.stream.Collectors.toSet()));assertEquals(2,result.stream().map(a->groups.get(a.usn())).distinct().count());
 }
 @Test void configuredTwoSeatDefaultRoomKeepsFixedSemesterOrderAcrossFourColumnsWithOverflow()throws Exception {
  List<Column> columns=java.util.stream.IntStream.range(0,4).mapToObj(c->new Column(
   java.util.stream.IntStream.range(0,3).mapToObj(b->new Bench(2,List.of(),2)).toList())).toList();
  Room room=room(new Layout(columns,"COLUMNS",true));room.mode="DEFAULT";when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(room));
  List<String> students=new ArrayList<>();Map<String,String> groups=new HashMap<>();
  for(int i=1;i<=10;i++){String u="1BI24IS"+String.format("%03d",i);students.add(u);groups.put(u,"3rd Semester");}
  for(int i=1;i<=12;i++){String u="1BI25IS"+String.format("%03d",i);students.add(u);groups.put(u,"5th Semester");}
  AllocationService service=new AllocationService(roomRepo,examRepo);
  assertEquals(24,service.seats(List.of(1L),false).size());assertEquals(36,service.seats(List.of(1L),true).size());
  Map<String,Object> suggested=service.suggestMixedRanges(students,List.of(1L),groups,"3rd Semester","5th Semester","B_A_B");
  assertEquals(22,suggested.get("assigned"));assertEquals(0,suggested.get("unassigned"));
  @SuppressWarnings("unchecked") List<RoomRange> ranges=(List<RoomRange>)suggested.get("ranges");
  List<Assignment> placed=service.generateByRanges(students,List.of(1L),ranges,groups,"MIXED","B_A_B","3rd Semester","5th Semester");
  service.validate(placed,students,List.of(1L),true);service.validateMixedPairing(placed,groups,List.of(1L));
  assertEquals(22,placed.size());assertTrue(placed.stream().noneMatch(a->a.seat().position()>3));
  assertTrue(placed.stream().collect(java.util.stream.Collectors.groupingBy(a->a.seat().column()+"|"+a.seat().bench())).values().stream().allMatch(bench->bench.size()<=3));
  for(int column=1;column<=4;column++){
   int c=column;
   List<Assignment> columnAssignments=placed.stream().filter(a->a.seat().column().equals("C"+c)).toList();
    assertTrue(columnAssignments.stream().filter(a->"MIXED".equals(a.phase()) && (a.seat().position()==1 || a.seat().position()==3)).allMatch(a->((c%2==1) ? "5th Semester" : "3rd Semester").equals(groups.get(a.usn()))));
    assertTrue(columnAssignments.stream().filter(a->"MIXED".equals(a.phase()) && a.seat().position()==2).allMatch(a->((c%2==1) ? "3rd Semester" : "5th Semester").equals(groups.get(a.usn()))));
  }
 }
 @Test void actualRoom612LayoutPairsEveryOccupiedMiddleColumnBenchAcrossSemesters()throws Exception {
  List<Column> columns=List.of(new Column(java.util.stream.IntStream.range(0,5).mapToObj(i->new Bench(3,List.of(),2)).toList()),new Column(java.util.stream.IntStream.range(0,5).mapToObj(i->new Bench(2,List.of(),1)).toList()),new Column(java.util.stream.IntStream.range(0,5).mapToObj(i->new Bench(3,List.of(),2)).toList()));Room lab=room(new Layout(columns));lab.mode="SPECIAL";when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(lab));List<String> eligible=new ArrayList<>();Map<String,String> groups=new HashMap<>();for(int i=1;i<=8;i++){String usn="1BI24IS"+String.format("%03d",i);eligible.add(usn);groups.put(usn,"3rd Semester");}for(int i=1;i<=8;i++){String usn="1BI25IS"+String.format("%03d",i);eligible.add(usn);groups.put(usn,"5th Semester");}
  var service=new AllocationService(roomRepo,examRepo);List<RoomRange> ranges=List.of(new RoomRange(1L,"1BI24IS001","1BI25IS008"));var result=service.generateByRanges(eligible,List.of(1L),ranges,groups,"MIXED","A_B_A","3rd Semester","5th Semester");service.validate(result,eligible,List.of(1L),true);service.validateRanges(result,ranges);service.validateMixedPairing(result,groups,List.of(1L));
  assertEquals(16,result.stream().filter(a->"MIXED".equals(a.phase())).count());assertEquals(8,result.stream().filter(a->"3rd Semester".equals(groups.get(a.usn()))).count());
  for(Assignment assignment:result.stream().filter(a->"MIXED".equals(a.phase())).toList()){
   int column=Integer.parseInt(assignment.seat().column().substring(1)),position=assignment.seat().position();
   boolean semesterAExpected=column==2 ? position%2==1 : (column+position)%2==0;
   assertEquals(semesterAExpected?"3rd Semester":"5th Semester",groups.get(assignment.usn()));
  }
 }
 @Test void balancedRangeSuggestionsUseSemesterEligibilityAndActualLanes()throws Exception {
  Room regular=room(new Layout(List.of(new Column(java.util.stream.IntStream.range(0,4).mapToObj(i->new Bench(2,List.of())).toList()))));regular.mode="DEFAULT";when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(regular));List<String> students=new ArrayList<>();Map<String,String> groups=new HashMap<>();for(int i=1;i<=10;i++){String u="1BI24IS"+String.format("%03d",i);students.add(u);groups.put(u,"3rd Semester");}for(int i=1;i<=2;i++){String u="1BI25IS"+String.format("%03d",i);students.add(u);groups.put(u,"5th Semester");}var suggestion=new AllocationService(roomRepo,examRepo).suggestMixedRanges(students,List.of(1L),groups,"3rd Semester","5th Semester");assertEquals(12,suggestion.get("assigned"));assertEquals(0,suggestion.get("unassigned"));Map<Long,Map<String,Integer>> counts=(Map<Long,Map<String,Integer>>)suggestion.get("roomCounts");assertEquals(10,counts.get(1L).get("3rd Semester"));assertEquals(2,counts.get(1L).get("5th Semester"));List<RoomRange> ranges=(List<RoomRange>)suggestion.get("ranges");assertEquals(Set.of("3rd Semester","5th Semester"),ranges.stream().map(RoomRange::semester).collect(java.util.stream.Collectors.toSet()));
 }
 @Test void room603UnequalCohortsSuggestsClosestBalancedSequentialRanges()throws Exception {
  Layout layout=new Layout(java.util.stream.IntStream.range(0,4).mapToObj(c->new Column(java.util.stream.IntStream.range(0,5).mapToObj(b->new Bench(2,List.of())).toList())).toList());Room room=room(layout);room.name="603";room.mode="DEFAULT";when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(room));List<String> students=new ArrayList<>();Map<String,String> groups=new HashMap<>();for(int i=1;i<=12;i++){String u="1BI24IS"+String.format("%03d",i);students.add(u);groups.put(u,"3rd Semester");}for(int i=1;i<=45;i++){String u="1BI25IS"+String.format("%03d",i);students.add(u);groups.put(u,"5th Semester");}var suggestion=new AllocationService(roomRepo,examRepo).suggestMixedRanges(students,List.of(1L),groups,"3rd Semester","5th Semester");assertEquals(57,suggestion.get("assigned"));assertEquals(0,suggestion.get("unassigned"));Map<Long,Map<String,Integer>> counts=(Map<Long,Map<String,Integer>>)suggestion.get("roomCounts");assertEquals(12,counts.get(1L).get("3rd Semester"));assertEquals(45,counts.get(1L).get("5th Semester"));List<RoomRange> ranges=(List<RoomRange>)suggestion.get("ranges");assertTrue(ranges.stream().filter(r->r.semester().equals("3rd Semester")).allMatch(r->r.startUsn().compareTo(r.endUsn())<=0));
 }
 @Test void balancedMixedRangesAllocateSingleSemesterOverflowForEitherMajority()throws Exception {
  Room room=room(new Layout(java.util.stream.IntStream.range(0,4).mapToObj(c->new Column(java.util.stream.IntStream.range(0,5).mapToObj(b->new Bench(2,List.of())).toList())).toList()));room.mode="DEFAULT";when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(room));
  for(int[] populations:new int[][]{{20,20},{14,20},{20,14}}) {
   List<String> students=new ArrayList<>();Map<String,String> groups=new HashMap<>();
   for(int i=1;i<=populations[0];i++){String u="1BI24IS"+String.format("%03d",i);students.add(u);groups.put(u,"3rd Semester");}
   for(int i=1;i<=populations[1];i++){String u="1BI25IS"+String.format("%03d",i);students.add(u);groups.put(u,"5th Semester");}
   AllocationService service=new AllocationService(roomRepo,examRepo);Map<String,Object> suggested=service.suggestMixedRanges(students,List.of(1L),groups,"3rd Semester","5th Semester");
   assertEquals(students.size(),suggested.get("assigned"));assertEquals(0,suggested.get("unassigned"));
   @SuppressWarnings("unchecked") List<RoomRange> ranges=(List<RoomRange>)suggested.get("ranges");
   List<Assignment> assignments=service.generateByRanges(students,List.of(1L),ranges,groups,"MIXED","A_B_A","3rd Semester","5th Semester");
   service.validate(assignments,students,List.of(1L),true);service.validateRanges(assignments,ranges,groups);service.validateMixedPairing(assignments,groups,List.of(1L));
   assertEquals(Math.min(populations[0],populations[1])*2,assignments.stream().filter(a->"MIXED".equals(a.phase())).count());
   assertEquals(Math.abs(populations[0]-populations[1]),assignments.stream().filter(a->"OVERFLOW".equals(a.phase())).count());
  }
 }
 @Test void multipleRoomSuggestionsKeepEarlierRoomsBalancedAndPutOverflowInLastRoom()throws Exception {
  Layout layout=new Layout(java.util.stream.IntStream.range(0,4).mapToObj(c->new Column(java.util.stream.IntStream.range(0,5).mapToObj(b->new Bench(2,List.of())).toList())).toList());Room first=room(layout),last=room(layout);last.id=2L;when(roomRepo.findAllById(List.of(1L,2L))).thenReturn(List.of(first,last));
  List<String> students=new ArrayList<>();Map<String,String> groups=new HashMap<>();for(int i=1;i<=20;i++){String u="1BI24IS"+String.format("%03d",i);students.add(u);groups.put(u,"3rd Semester");}for(int i=1;i<=26;i++){String u="1BI25IS"+String.format("%03d",i);students.add(u);groups.put(u,"5th Semester");}
  AllocationService service=new AllocationService(roomRepo,examRepo);Map<String,Object> suggestion=service.suggestMixedRanges(students,List.of(1L,2L),groups,"3rd Semester","5th Semester");@SuppressWarnings("unchecked") Map<Long,Map<String,Integer>> counts=(Map<Long,Map<String,Integer>>)suggestion.get("roomCounts");assertEquals(10,counts.get(1L).get("3rd Semester"));assertEquals(10,counts.get(1L).get("5th Semester"));assertEquals(10,counts.get(2L).get("3rd Semester"));assertEquals(16,counts.get(2L).get("5th Semester"));
  @SuppressWarnings("unchecked") List<RoomRange> ranges=(List<RoomRange>)suggestion.get("ranges");List<Assignment> assignments=service.generateByRanges(students,List.of(1L,2L),ranges,groups,"MIXED","A_B_A","3rd Semester","5th Semester");service.validate(assignments,students,List.of(1L,2L),true);service.validateRanges(assignments,ranges,groups);service.validateMixedPairing(assignments,groups,List.of(1L,2L));
 }
 @Test void pdfRoom603AllocatesThirtyStudentsPerAlternatingSectionSet()throws Exception {
  Room room=room(new Layout(java.util.stream.IntStream.range(0,4).mapToObj(c->new Column(java.util.stream.IntStream.range(0,5).mapToObj(b->new Bench(2,List.of())).toList())).toList()));room.mode="DEFAULT";when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(room));List<String> students=new ArrayList<>();Map<String,String> groups=new HashMap<>();for(int i=1;i<=30;i++){String u="1BI24IS"+String.format("%03d",i);students.add(u);groups.put(u,"3rd Semester");}for(int i=1;i<=30;i++){String u="1BI25IS"+String.format("%03d",i);students.add(u);groups.put(u,"5th Semester");}var service=new AllocationService(roomRepo,examRepo);var suggestion=service.suggestMixedRanges(students,List.of(1L),groups,"3rd Semester","5th Semester");Map<Long,Map<String,Integer>> counts=(Map<Long,Map<String,Integer>>)suggestion.get("roomCounts");assertEquals(30,counts.get(1L).get("3rd Semester"));assertEquals(30,counts.get(1L).get("5th Semester"));List<RoomRange> ranges=(List<RoomRange>)suggestion.get("ranges");List<String> selected=new ArrayList<>();selected.addAll(students.subList(0,30));selected.addAll(students.subList(30,60));var assignments=service.generateByRanges(selected,List.of(1L),ranges,groups,"MIXED","A_B_A","3rd Semester","5th Semester");service.validate(assignments,selected,List.of(1L),true);service.validateMixedPairing(assignments,groups,List.of(1L));for(List<Assignment> section:assignments.stream().collect(java.util.stream.Collectors.groupingBy(a->a.seat().column()+"|"+a.seat().position())).values())assertEquals(5,section.size());
 }
 @Test void room612EightVersusThirtySuggestsBalancedEightStudentRanges()throws Exception {
  Layout layout=new Layout(List.of(new Column(java.util.stream.IntStream.range(0,5).mapToObj(i->new Bench(3,List.of(),2)).toList()),new Column(java.util.stream.IntStream.range(0,5).mapToObj(i->new Bench(2,List.of(),1)).toList()),new Column(java.util.stream.IntStream.range(0,5).mapToObj(i->new Bench(3,List.of(),2)).toList())));Room lab=room(layout);lab.mode="SPECIAL";when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(lab));List<String> students=new ArrayList<>();Map<String,String> groups=new HashMap<>();for(int i=1;i<=8;i++){String u="1BI25IS"+String.format("%03d",i);students.add(u);groups.put(u,"3rd Semester");}for(int i=1;i<=30;i++){String u="1BI24IS"+String.format("%03d",i);students.add(u);groups.put(u,"5th Semester");}var service=new AllocationService(roomRepo,examRepo);var suggestion=service.suggestMixedRanges(students,List.of(1L),groups,"3rd Semester","5th Semester");assertEquals(38,suggestion.get("assigned"));assertEquals(0,suggestion.get("unassigned"));Map<Long,Map<String,Integer>> counts=(Map<Long,Map<String,Integer>>)suggestion.get("roomCounts");assertEquals(8,counts.get(1L).get("3rd Semester"));assertEquals(30,counts.get(1L).get("5th Semester"));@SuppressWarnings("unchecked") List<RoomRange> ranges=(List<RoomRange>)suggestion.get("ranges");List<String> selected=students.subList(0,38);List<Assignment> allocation=service.generateByRanges(selected,List.of(1L),ranges,groups,"MIXED","A_B_A","3rd Semester","5th Semester");service.validate(allocation,selected,List.of(1L),true);service.validateMixedPairing(allocation,groups,List.of(1L));
 }
 @Test void generatedRoom612AssignmentsAreSavedAndReloadWithoutSameSemesterPairs()throws Exception {
  List<Column> columns=List.of(new Column(java.util.stream.IntStream.range(0,5).mapToObj(i->new Bench(3,List.of(),2)).toList()),new Column(java.util.stream.IntStream.range(0,5).mapToObj(i->new Bench(2,List.of(),1)).toList()),new Column(java.util.stream.IntStream.range(0,5).mapToObj(i->new Bench(3,List.of(),2)).toList()));Room lab=room(new Layout(columns));lab.mode="SPECIAL";when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(lab));List<String> eligible=new ArrayList<>();Map<String,String> groups=new HashMap<>();for(int i=1;i<=8;i++){String usn="1BI24IS"+String.format("%03d",i);eligible.add(usn);groups.put(usn,"3rd Semester");}for(int i=1;i<=8;i++){String usn="1BI25IS"+String.format("%03d",i);eligible.add(usn);groups.put(usn,"5th Semester");}
  Exam exam=new Exam();exam.id=7L;exam.name="Room 612 verification";exam.studentsJson=Json.write(eligible);exam.studentGroupsJson=Json.write(groups);exam.roomIdsJson=Json.write(List.of(1L));exam.rangeRulesJson=Json.write(List.of(new RoomRange(1L,"1BI24IS001","1BI25IS008")));exam.seatingMode="MIXED";exam.semester="3rd Semester";exam.semesterB="5th Semester";exam.mixPattern="A_B_A";when(examRepo.findById(7L)).thenReturn(Optional.of(exam));when(examRepo.save(any())).thenAnswer(invocation->invocation.getArgument(0));AllocationService service=new AllocationService(roomRepo,examRepo);ApiController controller=new ApiController(roomRepo,examRepo,service,new StudentImportService());
  Map<String,Object> generated=controller.generate(7L,false,null);assertEquals(16,generated.get("assigned"));Exam saved=controller.save(7L);Exam reloaded=controller.exam(7L);assertTrue(saved.saved);List<Assignment> persisted=Json.assignments(reloaded.assignmentsJson);service.validate(persisted,eligible,List.of(1L),true);service.validateRanges(persisted,Json.read(reloaded.rangeRulesJson,new com.fasterxml.jackson.core.type.TypeReference<List<RoomRange>>(){}),groups);service.validateMixedPairing(persisted,groups,List.of(1L));assertEquals(16,persisted.stream().filter(a->"MIXED".equals(a.phase())).count());String chosen= reloaded.assignmentsJson;Map<String,Object> again=controller.generate(7L,true,null);assertEquals(chosen,reloaded.assignmentsJson,"Arrange again must preserve the saved arrangement until the proposal is chosen");controller.assignments(7L,Map.of("assignments",again.get("assignments")));controller.save(7L);Exam reloadedAgain=controller.exam(7L);assertEquals(Json.write(again.get("assignments")),reloadedAgain.assignmentsJson);service.validate(Json.assignments(reloadedAgain.assignmentsJson),eligible,List.of(1L),true);service.validateMixedPairing(Json.assignments(reloadedAgain.assignmentsJson),groups,List.of(1L));
 }
  @Test void examReloadFlagsStoredArrangementThatFailsToMaximizeCrossSemesterPairs()throws Exception {
   Room lab=room(new Layout(List.of(new Column(List.of(new Bench(2,List.of(),1),new Bench(2,List.of(),1))))));lab.mode="SPECIAL";when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(lab));Exam exam=new Exam();exam.id=8L;exam.seatingMode="MIXED";exam.studentsJson=Json.write(List.of("1BI24IS001","1BI24IS002","1BI25IS001"));exam.studentGroupsJson=Json.write(Map.of("1BI24IS001","3rd Semester","1BI24IS002","3rd Semester","1BI25IS001","5th Semester"));exam.roomIdsJson=Json.write(List.of(1L));exam.rangeRulesJson=Json.write(List.of(new RoomRange(1L,"1BI24IS001","1BI25IS001")));exam.assignmentsJson=Json.write(List.of(new Assignment("1BI24IS001",new Seat(1L,lab.name,"C1",1,1)),new Assignment("1BI24IS002",new Seat(1L,lab.name,"C1",1,2)),new Assignment("1BI25IS001",new Seat(1L,lab.name,"C1",2,1))));when(examRepo.findById(8L)).thenReturn(Optional.of(exam));ApiController controller=new ApiController(roomRepo,examRepo,new AllocationService(roomRepo,examRepo),new StudentImportService());assertNotNull(controller.exam(8L).arrangementWarning);
 }
 @Test void impossiblePairingLeavesSecondPairPositionFreeAndUsesOtherValidSeat()throws Exception {
  Room lab=room(new Layout(List.of(new Column(List.of(new Bench(2,List.of(),1),new Bench(1,List.of()))))));lab.mode="SPECIAL";when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(lab));List<String> students=List.of("1BI24IS001","1BI24IS002","1BI25IS001");Map<String,String> groups=Map.of(students.get(0),"3rd Semester",students.get(1),"3rd Semester",students.get(2),"5th Semester");var service=new AllocationService(roomRepo,examRepo);var result=service.generateByRanges(students,List.of(1L),List.of(new RoomRange(1L,"1BI24IS001","1BI25IS001")),groups,"MIXED","A_B_A","3rd Semester","5th Semester");service.validate(result,students,List.of(1L),true);service.validateMixedPairing(result,groups,List.of(1L));assertEquals(3,result.size());assertEquals(2,result.stream().filter(a->a.seat().bench()==1).count());assertEquals(1,result.stream().filter(a->a.seat().bench()==2).count());
 }
 @Test void oneSemesterPopulationUsesOnlyItsAlternatingSections()throws Exception {
   Layout layout=new Layout(List.of(new Column(java.util.stream.IntStream.range(0,10).mapToObj(i->new Bench(2,List.of())).toList()),new Column(java.util.stream.IntStream.range(0,10).mapToObj(i->new Bench(2,List.of())).toList())));Room lab=room(layout);lab.name="614 (Lab)";lab.mode="SPECIAL";when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(lab));List<String> students=new ArrayList<>();Map<String,String> groups=new HashMap<>();for(int i=1;i<=8;i++){String usn="1BI24IS"+String.format("%03d",i);students.add(usn);groups.put(usn,"3rd Semester");}groups.put("1BI25IS001","5th Semester");var service=new AllocationService(roomRepo,examRepo);List<RoomRange> ranges=List.of(new RoomRange(1L,students.get(0),students.get(7)));var result=service.generateByRanges(students,List.of(1L),ranges,groups,"MIXED","A_B_A","3rd Semester","5th Semester");service.validate(result,students,List.of(1L),true);service.validateRanges(result,ranges);service.validateMixedPairing(result,groups,List.of(1L));assertEquals(8,result.size());assertTrue(result.stream().allMatch(a->groups.get(a.usn()).equals("3rd Semester")));assertEquals(Set.of(1),result.stream().map(a->a.seat().position()).collect(java.util.stream.Collectors.toSet()));
 }
 @Test void remainingStudentUsesOnePositionOnAnotherPairBenchWhenCohortsAreUneven()throws Exception {
   Room lab=room(new Layout(List.of(new Column(List.of(new Bench(2,List.of()),new Bench(2,List.of()),new Bench(2,List.of()))))));lab.mode="SPECIAL";when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(lab));List<String> students=List.of("1BI24IS001","1BI24IS002","1BI25IS001","1BI25IS002","1BI25IS003");Map<String,String> groups=Map.of(students.get(0),"3rd Semester",students.get(1),"3rd Semester",students.get(2),"5th Semester",students.get(3),"5th Semester",students.get(4),"5th Semester");var service=new AllocationService(roomRepo,examRepo);var result=service.generateByRanges(students,List.of(1L),List.of(new RoomRange(1L,"1BI24IS001","1BI25IS003")),groups,"MIXED","A_B_A","3rd Semester","5th Semester");service.validate(result,students,List.of(1L),true);service.validateMixedPairing(result,groups,List.of(1L));assertEquals(5,result.size());assertEquals(1,result.stream().filter(a->a.seat().bench()==3).count());
 }
 @Test void specialRoomMixedInterleavingKeepsEachSemesterOrderAcrossDifferentBenchSizes()throws Exception {
  Layout layout=new Layout(List.of(new Column(List.of(new Bench(3,List.of(),2))),new Column(List.of(new Bench(2,List.of(),1))),new Column(List.of(new Bench(3,List.of(),2)))));Room lab=room(layout);lab.mode="SPECIAL";when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(lab));List<String> a=List.of("1BI24IS001","1BI24IS002","1BI24IS003"),b=List.of("1BI25IS001","1BI25IS002","1BI25IS003");List<String> students=new ArrayList<>();students.addAll(b);students.addAll(a);Map<String,String> groups=new HashMap<>();a.forEach(u->groups.put(u,"3rd Semester"));b.forEach(u->groups.put(u,"5th Semester"));var service=new AllocationService(roomRepo,examRepo);var result=service.generateByRanges(students,List.of(1L),List.of(new RoomRange(1L,"1BI24IS001","1BI25IS003")),groups,"MIXED","A_B_A","3rd Semester","5th Semester");service.validate(result,students,List.of(1L),true);
  assertEquals(a,result.stream().filter(x->groups.get(x.usn()).equals("3rd Semester")).sorted(Comparator.comparingInt(x->Integer.parseInt(x.seat().column().substring(1))*100+x.seat().position())).map(Assignment::usn).toList());assertEquals(b,result.stream().filter(x->groups.get(x.usn()).equals("5th Semester")).sorted(Comparator.comparingInt(x->Integer.parseInt(x.seat().column().substring(1))*100+x.seat().position())).map(Assignment::usn).toList());assertEquals(6,result.size());assertEquals(6,result.stream().map(Assignment::usn).distinct().count());
 }
 @Test void blockedPhysicalPositionIsExcludedInBothSpecialRoomModes()throws Exception {
  Room lab=room(new Layout(List.of(new Column(List.of(new Bench(3,List.of(2),2))))));lab.mode="SPECIAL";when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(lab));var service=new AllocationService(roomRepo,examRepo);assertEquals(Set.of(1),service.seats(List.of(1L),false).stream().map(Seat::position).collect(java.util.stream.Collectors.toSet()));assertEquals(Set.of(1,3),service.seats(List.of(1L),true).stream().map(Seat::position).collect(java.util.stream.Collectors.toSet()));
 }
 @Test void mixedPlacementPreservesRoomRangesAndAlternatesOrderedGroupsAcrossRooms()throws Exception {
  Layout saved=new Layout(List.of(new Column(java.util.stream.IntStream.range(0,4).mapToObj(i->new Bench(2,List.of())).toList())));Room first=room(saved),second=room(saved);first.name="603";second.id=2L;second.name="605";when(roomRepo.findAllById(List.of(1L,2L))).thenReturn(List.of(first,second));
  List<String> students=List.of("1BI25IS003","1BI24IS003","1BI25IS001","1BI24IS001","1BI25IS002","1BI24IS002");Map<String,String> groups=new HashMap<>();for(String u:students)groups.put(u,u.startsWith("1BI24")?"3rd Semester":"5th Semester");
  List<RoomRange> ranges=List.of(new RoomRange(1L,"1BI24IS001","1BI24IS002"),new RoomRange(1L,"1BI25IS001","1BI25IS001"),new RoomRange(2L,"1BI24IS003","1BI24IS003"),new RoomRange(2L,"1BI25IS002","1BI25IS003"));var service=new AllocationService(roomRepo,examRepo);var result=service.generateByRanges(students,List.of(1L,2L),ranges,groups,"MIXED","A_B_A","3rd Semester","5th Semester");service.validate(result,students,List.of(1L,2L),true);service.validateRanges(result,ranges);
  assertEquals(List.of("1BI24IS001","1BI24IS002"),result.stream().filter(a->a.seat().roomId().equals(1L)&&groups.get(a.usn()).equals("3rd Semester")).map(Assignment::usn).sorted().toList());
  assertEquals(List.of("1BI25IS001"),result.stream().filter(a->a.seat().roomId().equals(1L)&&groups.get(a.usn()).equals("5th Semester")).map(Assignment::usn).toList());
  List<Assignment> secondRoom=result.stream().filter(a->a.seat().roomId().equals(2L)).toList();assertEquals(3,secondRoom.size());assertEquals(2,secondRoom.stream().filter(a->"MIXED".equals(a.phase())).count());assertEquals(1,secondRoom.stream().filter(a->"OVERFLOW".equals(a.phase())).count());
 }
 @Test void rangeRulesRejectRoomCapacityOverflow()throws Exception {
  Room special=room(new Layout(List.of(new Column(List.of(new Bench(1,List.of()),new Bench(2,List.of()))))));special.mode="SPECIAL";when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(special));
  var service=new AllocationService(roomRepo,examRepo);var error=assertThrows(IllegalArgumentException.class,()->service.generateByRanges(List.of("1BI24IS001","1BI24IS002","1BI24IS003","1BI24IS004"),List.of(1L),List.of(new RoomRange(1L,"1BI24IS001","1BI24IS004"))));
  assertTrue(error.getMessage().contains("4 students in its ranges but only 3 available seats"));
 }
 @Test void duplicateOrBlockedSeatAssignmentsAreRejected()throws Exception {
  Layout l=new Layout(List.of(new Column(List.of(new Bench(2,List.of(2))))));Room special=room(l);special.mode="SPECIAL";when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(special));
  var service=new AllocationService(roomRepo,examRepo);var eligible=List.of("AB12345678","CD12345678");
  assertThrows(IllegalArgumentException.class,()->service.validate(List.of(new Assignment(eligible.get(0),new Seat(1L,"612 (Lab)","C1",1,1)),new Assignment(eligible.get(0),new Seat(1L,"612 (Lab)","C1",1,1))),eligible,List.of(1L)));
  assertThrows(IllegalArgumentException.class,()->service.validate(List.of(new Assignment(eligible.get(0),new Seat(1L,"612 (Lab)","C1",1,2)),new Assignment(eligible.get(1),new Seat(1L,"612 (Lab)","C1",1,1))),eligible,List.of(1L)));
  assertTrue(assertThrows(IllegalArgumentException.class,()->service.validate(List.of(new Assignment(eligible.get(0),new Seat(1L,"612 (Lab)","C1",1,1)),new Assignment(eligible.get(1),new Seat(1L,"612 (Lab)","C1",1,1))),eligible,List.of(1L))).getMessage().contains("assigned more than once"));
 }
 @Test void missingAndOverlappingRangesAreRejected()throws Exception {
  when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(room(new Layout(List.of(new Column(List.of(new Bench(3,List.of()))))))));var service=new AllocationService(roomRepo,examRepo);
  assertTrue(assertThrows(IllegalArgumentException.class,()->service.generateByRanges(List.of("1BI24IS005"),List.of(1L),List.of(new RoomRange(1L,"1BI24IS001","1BI24IS005"),new RoomRange(1L,"1BI24IS005","1BI24IS020")))).getMessage().contains("matches more than one"));
  assertTrue(assertThrows(IllegalArgumentException.class,()->service.generateByRanges(List.of("1BI24IS010"),List.of(1L),List.of(new RoomRange(1L,"1BI24IS001","1BI24IS005")))).getMessage().contains("No room range includes"));
 }
 @Test void suggestionEndpointReturnsRangesForEachRequestedCircularOffset()throws Exception {
  Layout fiveSeats=new Layout(List.of(new Column(java.util.stream.IntStream.range(0,5).mapToObj(i->new Bench(1,List.of())).toList())));
  List<Long> ids=List.of(1L,2L,3L);List<Room> selected=new ArrayList<>();
  for(int i=0;i<ids.size();i++){Room room=room(fiveSeats);room.id=ids.get(i);room.name="Room "+ids.get(i);room.mode="SPECIAL";selected.add(room);}
  when(roomRepo.findAllById(ids)).thenReturn(selected);
  List<String> usns=java.util.stream.IntStream.rangeClosed(1,15).mapToObj(i->"1BI24IS"+String.format("%03d",i)).toList();
  Exam exam=new Exam();exam.id=88L;exam.studentsJson=Json.write(usns);exam.roomIdsJson=Json.write(ids);
  when(examRepo.findById(88L)).thenReturn(Optional.of(exam));
  ApiController controller=new ApiController(roomRepo,examRepo,new AllocationService(roomRepo,examRepo),new StudentImportService());
  Map<String,Object> first=controller.reshuffleRanges(88L,Map.of("shiftOffset",0));
  Map<String,Object> second=controller.reshuffleRanges(88L,Map.of("shiftOffset",first.get("nextOffset")));
  Map<String,Object> third=controller.reshuffleRanges(88L,Map.of("shiftOffset",second.get("nextOffset")));
  assertEquals(usns.get(0),((List<String>)first.get("studentOrder")).get(0));
  assertEquals(usns.get(0),((List<String>)second.get("studentOrder")).get(0));
  assertEquals(usns.get(0),((List<String>)third.get("studentOrder")).get(0));
  assertNotEquals(first.get("ranges"),second.get("ranges"));
  assertNotEquals(second.get("ranges"),third.get("ranges"));
  assertEquals(first.get("ranges"),controller.reshuffleRanges(88L,Map.of("shiftOffset",third.get("nextOffset"))).get("ranges"));
 }
 @Test void circularSuggestionUsesSinglePositionShiftForTwoStudentsAndNoShiftForOne()throws Exception {
  Room room=room(new Layout(List.of(new Column(List.of(new Bench(2,List.of()))))));room.mode="SPECIAL";
  when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(room));
  AllocationService service=new AllocationService(roomRepo,examRepo);
  List<String> two=List.of("1BI24IS001","1BI24IS002");
  Map<String,Object> first=service.suggestRanges(two,List.of(1L),0);
  Map<String,Object> second=service.suggestRanges(two,List.of(1L),(Integer)first.get("nextOffset"));
  assertEquals(0,first.get("shiftStep"));
  assertEquals(two.get(0),((List<String>)second.get("studentOrder")).get(0));
  Map<String,Object> only=service.suggestRanges(List.of(two.get(0)),List.of(1L),0);
  assertEquals(0,only.get("shiftStep"));
  assertEquals(0,only.get("nextOffset"));
 }
 @Test void mixedSuggestionsRotateContiguousBlocksForBothSemesters()throws Exception {
  List<Long> ids=List.of(1L,2L,3L,4L);List<Room> rooms=new ArrayList<>();
  for(Long id:ids){Room r=room(new Layout(List.of(new Column(java.util.stream.IntStream.range(0,30).mapToObj(i->new Bench(2,List.of())).toList()))));r.id=id;r.mode="SPECIAL";rooms.add(r);}
  when(roomRepo.findAllById(ids)).thenReturn(rooms);
  List<String> students=new ArrayList<>();Map<String,String> groups=new HashMap<>();
  for(int i=1;i<=80;i++){String a="1BI24IS"+String.format("%03d",i),b="1BI25IS"+String.format("%03d",i);students.add(a);students.add(b);groups.put(a,"3rd Semester");groups.put(b,"5th Semester");}
  AllocationService service=new AllocationService(roomRepo,examRepo);List<Map<String,Object>> suggestions=new ArrayList<>();
  for(int offset=0;offset<4;offset++)suggestions.add(service.suggestMixedRanges(students,ids,groups,"3rd Semester","5th Semester","B_A_B",offset));
  for(String semester:List.of("3rd Semester","5th Semester")){
   List<Map<Long,String>> starts=new ArrayList<>();
   for(Map<String,Object> suggestion:suggestions){@SuppressWarnings("unchecked") List<RoomRange> ranges=(List<RoomRange>)suggestion.get("ranges");Map<Long,String> byRoom=new HashMap<>();
    for(RoomRange range:ranges)if(semester.equals(range.semester())){assertTrue(range.startUsn().compareTo(range.endUsn())<=0);byRoom.put(range.roomId(),range.startUsn());}
    assertEquals(4,byRoom.size());starts.add(byRoom);
   }
   for(int i=0;i<4;i++)assertNotEquals(starts.get(i),starts.get((i+1)%4),"semester blocks should rotate on each click");
  }
  assertEquals(160,suggestions.get(0).get("assigned"));assertEquals(0,suggestions.get(0).get("unassigned"));
 }
 @Test void unequalRoomMixedSuggestionsRespectEachRoomCapacityAcrossSixOffsets()throws Exception {
  List<Long> ids=List.of(1L,2L,3L,4L,5L,6L);List<Integer> capacities=List.of(84,84,84,84,48,80);List<Room> rooms=new ArrayList<>();
  for(int i=0;i<ids.size();i++){
   int cap=capacities.get(i);Layout layout=new Layout(List.of(new Column(java.util.stream.IntStream.range(0,cap/2).mapToObj(j->new Bench(2,List.of())).toList())));
   Room r=room(layout);r.id=ids.get(i);r.name=i==4?"Room 618":"Room "+ids.get(i);r.mode="SPECIAL";rooms.add(r);
  }
  when(roomRepo.findAllById(ids)).thenReturn(rooms);
  List<String> students=new ArrayList<>();Map<String,String> groups=new HashMap<>();
  for(int i=1;i<=206;i++){String a="1BI24IS"+String.format("%03d",i),b="1BI25IS"+String.format("%03d",i);students.add(a);students.add(b);groups.put(a,"3rd Semester");groups.put(b,"5th Semester");}
  AllocationService service=new AllocationService(roomRepo,examRepo);List<Map<String,Object>> rounds=new ArrayList<>();
  for(int offset=0;offset<6;offset++)rounds.add(service.suggestMixedRanges(students,ids,groups,"3rd Semester","5th Semester","B_A_B",offset));
  List<Map<Long,Map<String,Integer>>> countsByRound=new ArrayList<>();
  for(Map<String,Object> result:rounds){
   assertEquals(412,result.get("assigned"));assertEquals(0,result.get("unassigned"));
   @SuppressWarnings("unchecked") Map<Long,Map<String,Integer>> counts=(Map<Long,Map<String,Integer>>)result.get("roomCounts");
   @SuppressWarnings("unchecked") Map<Long,Integer> available=(Map<Long,Integer>)result.get("roomCapacity");countsByRound.add(counts);
   int assigned=0;for(Long id:ids){int roomAssigned=counts.get(id).values().stream().mapToInt(Integer::intValue).sum();assertTrue(roomAssigned<=available.get(id),"room "+id+" exceeds its capacity");assigned+=roomAssigned;}
   assertEquals(412,assigned);
   @SuppressWarnings("unchecked") List<RoomRange> ranges=(List<RoomRange>)result.get("ranges");
   for(String semester:List.of("3rd Semester","5th Semester"))for(Long id:ids){List<RoomRange> own=ranges.stream().filter(x->x.roomId().equals(id)&&semester.equals(x.semester())).toList();assertTrue(own.size()<=1,"a room must have one contiguous serial range per semester");if(!own.isEmpty())assertTrue(own.get(0).startUsn().compareTo(own.get(0).endUsn())<=0);}
   List<Assignment> generated=service.generateByRanges(students,ids,ranges,groups,"MIXED","B_A_B","3rd Semester","5th Semester");
   assertEquals(412,generated.size());service.validate(generated,students,ids,true);service.validateMixedPairing(generated,groups,ids);
  }
  for(int i=0;i<5;i++)for(String semester:List.of("3rd Semester","5th Semester")){
   @SuppressWarnings("unchecked") List<RoomRange> before=(List<RoomRange>)rounds.get(i).get("ranges");
   @SuppressWarnings("unchecked") List<RoomRange> after=(List<RoomRange>)rounds.get(i+1).get("ranges");
   Map<Long,String> beforeByRoom=new HashMap<>(),afterByRoom=new HashMap<>();
   before.stream().filter(x->semester.equals(x.semester())).forEach(x->beforeByRoom.put(x.roomId(),x.startUsn()));
   after.stream().filter(x->semester.equals(x.semester())).forEach(x->afterByRoom.put(x.roomId(),x.startUsn()));
   assertNotEquals(beforeByRoom,afterByRoom);
  }
 }
 @Test void unequalCohortSpillUsesRemainingSingleSeatsAndPreviewsAtEveryOffset()throws Exception {
  List<Long> ids=List.of(1L,2L,3L,4L,5L);List<Integer> capacities=List.of(84,72,80,84,92);List<Room> rooms=new ArrayList<>();
  for(int i=0;i<ids.size();i++){int capacity=capacities.get(i);Room r=room(new Layout(List.of(new Column(java.util.stream.IntStream.range(0,capacity/2).mapToObj(j->new Bench(2,List.of())).toList()))));r.id=ids.get(i);r.name=List.of("603 mix","606 mix","605 mix","Room 4","Room 5").get(i);r.mode="SPECIAL";rooms.add(r);}
  when(roomRepo.findAllById(ids)).thenReturn(rooms);
  List<String> students=new ArrayList<>();Map<String,String> groups=new HashMap<>();
  for(int i=1;i<=198;i++){String usn="1BI24IS"+String.format("%03d",i);students.add(usn);groups.put(usn,"3rd Semester");}
  for(int i=1;i<=209;i++){String usn="1BI25IS"+String.format("%03d",i);students.add(usn);groups.put(usn,"5th Semester");}
  AllocationService service=new AllocationService(roomRepo,examRepo);
  for(int offset=0;offset<5;offset++){
   Map<String,Object> suggestion=service.suggestMixedRanges(students,ids,groups,"3rd Semester","5th Semester","B_A_B",offset);
   assertEquals(407,suggestion.get("assigned"));assertEquals(0,suggestion.get("unassigned"));
   @SuppressWarnings("unchecked") Map<Long,Map<String,Integer>> counts=(Map<Long,Map<String,Integer>>)suggestion.get("roomCounts");
   @SuppressWarnings("unchecked") Map<Long,Integer> roomCapacity=(Map<Long,Integer>)suggestion.get("roomCapacity");
   for(Long id:ids)assertTrue(counts.get(id).values().stream().mapToInt(Integer::intValue).sum()<=roomCapacity.get(id),"room "+id+" exceeds available seats");
   @SuppressWarnings("unchecked") List<RoomRange> ranges=(List<RoomRange>)suggestion.get("ranges");
   List<Assignment> preview=service.generateByRanges(students,ids,ranges,groups,"MIXED","B_A_B","3rd Semester","5th Semester");
   service.validate(preview,students,ids,true);service.validateMixedPairing(preview,groups,ids);assertEquals(407,preview.size());
  }
 }

 @Test void asymmetricSpecialRoomSuggestionsAndManualEqualRangesSharePlacementFeasibility()throws Exception {
  Column first=new Column(java.util.stream.IntStream.range(0,6)
    .mapToObj(i->new Bench(3,i==0?List.of(1,3):List.of())).toList());
  Column second=new Column(java.util.stream.IntStream.range(0,14)
    .mapToObj(i->new Bench(3,List.of())).toList());
  Room room=room(new Layout(List.of(first,second)));room.mode="SPECIAL";
  when(roomRepo.findAllById(List.of(1L))).thenReturn(List.of(room));
  AllocationService service=new AllocationService(roomRepo,examRepo);
  assertEquals(58,service.seats(List.of(1L),true).size());
  assertEquals(24,service.laneCapacities(service.seats(List.of(1L),true),Set.of(1,2))[0]);
  assertEquals(34,service.laneCapacities(service.seats(List.of(1L),true),Set.of(1,2))[1]);
  List<String> students=new ArrayList<>();Map<String,String> groups=new HashMap<>();
  for(int i=1;i<=26;i++){String u="1BI24IS"+String.format("%03d",i);students.add(u);groups.put(u,"3rd Semester");}
  for(int i=1;i<=26;i++){String u="1BI25IS"+String.format("%03d",i);students.add(u);groups.put(u,"7th Semester");}
  for(int offset=0;offset<6;offset++){
   Map<String,Object> suggested=service.suggestMixedRanges(students,List.of(1L),groups,"3rd Semester","7th Semester","B_A_B",offset);
   assertEquals(52,suggested.get("assigned"));
   @SuppressWarnings("unchecked") List<RoomRange> suggestedRanges=(List<RoomRange>)suggested.get("ranges");
   List<Assignment> suggestedAllocation=service.generateByRanges(students,List.of(1L),suggestedRanges,groups,"MIXED","B_A_B","3rd Semester","7th Semester");
   assertEquals(52,suggestedAllocation.size());service.validate(suggestedAllocation,students,List.of(1L),true);service.validateMixedPairing(suggestedAllocation,groups,List.of(1L));
   List<RoomRange> manual=List.of(new RoomRange(1L,"1BI24IS001","1BI24IS026","3rd Semester"),new RoomRange(1L,"1BI25IS001","1BI25IS026","7th Semester"));
   List<Assignment> manualAllocation=service.generateByRanges(students,List.of(1L),manual,groups,"MIXED","B_A_B","3rd Semester","7th Semester");
   assertEquals(52,manualAllocation.size());service.validate(manualAllocation,students,List.of(1L),true);service.validateMixedPairing(manualAllocation,groups,List.of(1L));
  }
 }

 @Test void sharedPlacementMatrixKeepsSuggestionsGeneratableAcrossSixOffsets()throws Exception {
  List<Room> selected=new ArrayList<>();List<Long> ids=java.util.stream.LongStream.rangeClosed(1,6).boxed().toList();
  selected.add(configuredRoom(1L,"Default two",4,4,2,"DEFAULT",List.of()));
  selected.add(configuredRoom(2L,"Default three",4,5,3,"DEFAULT",List.of()));
  selected.add(configuredRoom(3L,"Special two",4,9,2,"SPECIAL",List.of()));
  selected.add(configuredRoom(4L,"Special three blocked",4,7,3,"SPECIAL",List.of(1,3,5,7,9,11,13,15)));
  selected.add(configuredRoom(5L,"Default two large",4,7,2,"DEFAULT",List.of()));
  selected.add(configuredRoom(6L,"Special three large",4,8,3,"SPECIAL",List.of(1,3,5,7)));
  when(roomRepo.findAllById(ids)).thenReturn(selected);
  selected.forEach(room->when(roomRepo.findAllById(List.of(room.id))).thenReturn(List.of(room)));
  AllocationService service=new AllocationService(roomRepo,examRepo);
  assertEquals(List.of(48,60,72,76,84,92),selected.stream().map(r->{try{return service.seats(List.of(r.id),true).size();}catch(Exception e){throw new RuntimeException(e);}}).toList());
  for(int[] cohorts:new int[][]{{203,204},{210,210},{190,230}}){
   List<String> students=new ArrayList<>();Map<String,String> groups=new HashMap<>();
   for(int i=1;i<=cohorts[0];i++){String u="1BI24IS"+String.format("%03d",i);students.add(u);groups.put(u,"3rd Semester");}
   for(int i=1;i<=cohorts[1];i++){String u="1BI25IS"+String.format("%03d",i);students.add(u);groups.put(u,"7th Semester");}
   for(int offset=0;offset<6;offset++){
    Map<String,Object> suggestion=service.suggestMixedRanges(students,ids,groups,"3rd Semester","7th Semester","A_B_A",offset);
    assertEquals(students.size(),suggestion.get("assigned"));assertEquals(0,suggestion.get("unassigned"));
    @SuppressWarnings("unchecked") List<RoomRange> ranges=(List<RoomRange>)suggestion.get("ranges");
    List<Assignment> generated=service.generateByRanges(students,ids,ranges,groups,"MIXED","A_B_A","3rd Semester","7th Semester");
    assertEquals(students.size(),generated.size());service.validate(generated,students,ids,true);service.validateMixedPairing(generated,groups,ids);service.validateRanges(generated,ranges,groups);
   }
  }
 }

 private Room configuredRoom(Long id,String name,int columns,int benches,int positions,String mode,List<Integer> blocked)throws Exception{
  List<Column> layout=java.util.stream.IntStream.range(0,columns).mapToObj(c->new Column(
    java.util.stream.IntStream.range(0,benches).mapToObj(b->new Bench(positions,
      blocked.contains(c*benches+b)?List.of(1):List.of())).toList())).toList();
  Room room=room(new Layout(layout));room.id=id;room.name=name;room.mode=mode;return room;
 }
}
