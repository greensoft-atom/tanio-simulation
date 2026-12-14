#define UNITY_ASSERTIONS
using System;
using System.Collections.Generic;
using System.Reflection;
using UnityEngine.StyleSheets;

namespace UnityEngine.Experimental.UIElements.StyleSheets;

internal static class StyleSheetCache
{
	private struct SheetHandleKey(StyleSheet sheet, int index)
	{
		public readonly int sheetInstanceID = sheet.GetInstanceID();

		public readonly int index = index;
	}

	private class SheetHandleKeyComparer : IEqualityComparer<SheetHandleKey>
	{
		public bool Equals(SheetHandleKey x, SheetHandleKey y)
		{
			return x.sheetInstanceID == y.sheetInstanceID && x.index == y.index;
		}

		public int GetHashCode(SheetHandleKey key)
		{
			return key.sheetInstanceID.GetHashCode() ^ key.index.GetHashCode();
		}
	}

	private static SheetHandleKeyComparer s_Comparer;

	private static Dictionary<SheetHandleKey, int> s_EnumToIntCache;

	private static Dictionary<SheetHandleKey, StylePropertyID[]> s_RulePropertyIDsCache;

	private static Dictionary<string, StylePropertyID> s_NameToIDCache;

	static StyleSheetCache()
	{
		s_Comparer = new SheetHandleKeyComparer();
		s_EnumToIntCache = new Dictionary<SheetHandleKey, int>(s_Comparer);
		s_RulePropertyIDsCache = new Dictionary<SheetHandleKey, StylePropertyID[]>(s_Comparer);
		s_NameToIDCache = new Dictionary<string, StylePropertyID>();
		FieldInfo[] fields = typeof(VisualElementStyles).GetFields();
		FieldInfo[] array = fields;
		foreach (FieldInfo element in array)
		{
			StylePropertyAttribute stylePropertyAttribute = (StylePropertyAttribute)Attribute.GetCustomAttribute(element, typeof(StylePropertyAttribute));
			if (stylePropertyAttribute != null)
			{
				s_NameToIDCache.Add(stylePropertyAttribute.propertyName, stylePropertyAttribute.propertyID);
			}
		}
	}

	internal static void ClearCaches()
	{
		s_EnumToIntCache.Clear();
		s_RulePropertyIDsCache.Clear();
	}

	internal static int GetEnumValue<T>(StyleSheet sheet, StyleValueHandle handle)
	{
		Debug.Assert(handle.valueType == StyleValueType.Enum);
		SheetHandleKey key = new SheetHandleKey(sheet, handle.valueIndex);
		if (!s_EnumToIntCache.TryGetValue(key, out var value))
		{
			string value2 = sheet.ReadEnum(handle).Replace("-", string.Empty);
			object obj = Enum.Parse(typeof(T), value2, ignoreCase: true);
			value = (int)obj;
			s_EnumToIntCache.Add(key, value);
		}
		Debug.Assert(Enum.GetName(typeof(T), value) != null);
		return value;
	}

	internal static StylePropertyID[] GetPropertyIDs(StyleSheet sheet, int ruleIndex)
	{
		SheetHandleKey key = new SheetHandleKey(sheet, ruleIndex);
		if (!s_RulePropertyIDsCache.TryGetValue(key, out var value))
		{
			StyleRule styleRule = sheet.rules[ruleIndex];
			value = new StylePropertyID[styleRule.properties.Length];
			for (int i = 0; i < value.Length; i++)
			{
				value[i] = GetPropertyID(styleRule.properties[i].name);
			}
			s_RulePropertyIDsCache.Add(key, value);
		}
		return value;
	}

	private static StylePropertyID GetPropertyID(string name)
	{
		if (!s_NameToIDCache.TryGetValue(name, out var value))
		{
			return StylePropertyID.Custom;
		}
		return value;
	}
}
