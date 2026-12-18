package com.fastchickenshr.peckingorder;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Cases kept in memory, for tests and small programs. Safe to share between threads. */
public final class InMemoryCaseStore implements CaseStore {
  private final Map<String, List<Happening>> cases = new LinkedHashMap<>();

  @Override
  public synchronized List<Happening> history(String caseId) {
    return List.copyOf(cases.getOrDefault(caseId, List.of()));
  }

  @Override
  public synchronized void append(String caseId, List<Happening> happenings, int expectedLength) {
    List<Happening> record = cases.computeIfAbsent(caseId, id -> new ArrayList<>());
    if (record.size() != expectedLength) {
      if (record.isEmpty()) cases.remove(caseId);
      throw new Changed(caseId, expectedLength, record.size());
    }
    record.addAll(happenings);
  }

  @Override
  public synchronized List<String> cases() {
    return List.copyOf(cases.keySet());
  }
}
