using System;
using UnityEngine.StyleSheets;

namespace UnityEngine.Experimental.UIElements.StyleSheets;

internal static class StyleSheetExtensions
{
	public static void Apply(this StyleSheet sheet, StyleValueHandle handle, int specificity, ref Style<float> property)
	{
		if (handle.valueType == StyleValueType.Keyword && handle.valueIndex == 2)
		{
			Apply(0f, specificity, ref property);
		}
		else
		{
			Apply(sheet.ReadFloat(handle), specificity, ref property);
		}
	}

	public static void Apply(this StyleSheet sheet, StyleValueHandle handle, int specificity, ref Style<Color> property)
	{
		if (handle.valueType == StyleValueType.Keyword && handle.valueIndex == 2)
		{
			Apply(default, specificity, ref property);
		}
		else
		{
			Apply(sheet.ReadColor(handle), specificity, ref property);
		}
	}

	public static void Apply(this StyleSheet sheet, StyleValueHandle handle, int specificity, ref Style<int> property)
	{
		if (handle.valueType == StyleValueType.Keyword && handle.valueIndex == 2)
		{
			Apply(0, specificity, ref property);
		}
		else
		{
			Apply((int)sheet.ReadFloat(handle), specificity, ref property);
		}
	}

	public static void Apply(this StyleSheet sheet, StyleValueHandle handle, int specificity, ref Style<bool> property)
	{
		bool val = sheet.ReadKeyword(handle) == StyleValueKeyword.True;
		if (handle.valueType == StyleValueType.Keyword && handle.valueIndex == 2)
		{
			Apply(val: false, specificity, ref property);
		}
		else
		{
			Apply(val, specificity, ref property);
		}
	}

	public static void Apply<T>(this StyleSheet sheet, StyleValueHandle handle, int specificity, ref Style<int> property) where T : struct
	{
		if (handle.valueType == StyleValueType.Keyword && handle.valueIndex == 2)
		{
			Apply(0, specificity, ref property);
		}
		else
		{
			Apply(StyleSheetCache.GetEnumValue<T>(sheet, handle), specificity, ref property);
		}
	}

	public static void Apply<T>(this StyleSheet sheet, StyleValueHandle handle, int specificity, LoadResourceFunction loadResourceFunc, ref Style<T> property) where T : Object
	{
		if (handle.valueType == StyleValueType.Keyword && handle.valueIndex == 5)
		{
			Apply((T)null, specificity, ref property);
			return;
		}
		string text = sheet.ReadResourcePath(handle);
		if (!string.IsNullOrEmpty(text))
		{
			T val = loadResourceFunc(text, typeof(T)) as T;
			if (val != null)
			{
				Apply(val, specificity, ref property);
			}
			else
			{
				Debug.LogWarning($"{typeof(T).Name} resource not found for path: {text}");
			}
		}
	}

	private static void Apply<T>(T val, int specificity, ref Style<T> property)
	{
		property.Apply(new Style<T>(val, specificity), StylePropertyApplyMode.CopyIfMoreSpecific);
	}

	public static string ReadAsString(this StyleSheet sheet, StyleValueHandle handle)
	{
		string empty = string.Empty;
		return handle.valueType switch
		{
			StyleValueType.Float => sheet.ReadFloat(handle).ToString(), 
			StyleValueType.Color => sheet.ReadColor(handle).ToString(), 
			StyleValueType.ResourcePath => sheet.ReadResourcePath(handle), 
			StyleValueType.String => sheet.ReadString(handle), 
			StyleValueType.Enum => sheet.ReadEnum(handle), 
			StyleValueType.Keyword => sheet.ReadKeyword(handle).ToString(), 
			_ => throw new ArgumentException("Unhandled type " + handle.valueType), 
		};
	}
}
