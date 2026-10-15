package com.hallo.fw.util;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * @author zhangxiaofeng@hyron.com
 * @date 2023/07/06
 */
public class FWList {
  public static <E> List<E> create() {
    return new ArrayList<E>();
  }

  public static <E> List<E> create(E... list) {
    List<E> result = new ArrayList<E>();

    for (E e : list) {
      result.add(e);
    }
    return result;
  }

  public static <E> E first(List<E> list) {
    if (list == null || list.size() == 0) {
      return null;
    }

    return list.get(0);
  }

  public static <E> boolean isEmpty(List<E> list) {
    if (list == null || list.size() == 0) {
      return true;
    }
    return false;
  }

  public static <E> boolean isEmpty(E[] list) {
    if (list == null || list.length == 0) {
      return true;
    }
    return false;
  }

  public static <E> List<E> toList(E[] arr) {
    if (arr == null) {
      return new ArrayList<E>();
    }
    return new ArrayList<E>(Arrays.asList(arr));
  }

  public static List<Integer> intersect(List<Integer> list1, List<Integer> list2) {
    if (list1 == null || list2 == null) {
      return null;
    }

    List<Integer> list = FWList.create();

    for (Integer i : list1) {
      if (list2.contains(i)) {
        list.add(i);
      }
    }

    return list;
  }

  public static <T> List<T> subList(List<T> list, int from, int length) {
    if (from < 0 || FWList.isEmpty(list))
      return FWList.create();

    if (from + length <= list.size())
      return list.subList(from, from + length);

    return list.subList(from, list.size());
  }

  public static <E> List<List<E>> partition(List<E> source, int n) {
    List<List<E>> result = new ArrayList<>();
    int remainder = source.size() % n; // (先计算出余数)
    int number = source.size() / n; // 然后是商
    int offset = 0;// 偏移量
    for (int i = 0; i < n; i++) {
      List<E> value;
      if (remainder > 0) {
        value = source.subList(i * number + offset, (i + 1) * number + offset + 1);
        remainder--;
        offset++;
      } else {
        value = source.subList(i * number + offset, (i + 1) * number + offset);
      }
      result.add(value);
    }
    return result;
  }

  public static boolean contains(String[] strs, String str) {
    for (String s : strs) {
      if (s == null && str == null)
        return true;
      else if (s != null && s.equals(str))
        return true;
    }
    return false;
  }
}
