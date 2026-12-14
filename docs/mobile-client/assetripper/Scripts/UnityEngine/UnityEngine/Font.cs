using System;
using System.ComponentModel;
using System.Diagnostics;
using System.Runtime.CompilerServices;
using System.Threading;
using UnityEngine.Internal;
using UnityEngine.Scripting;

namespace UnityEngine;

public sealed class Font : Object
{
	[EditorBrowsable(EditorBrowsableState.Never)]
	public delegate void FontTextureRebuildCallback();

	[DebuggerBrowsable(DebuggerBrowsableState.Never)]
	private static Action<Font> textureRebuilt__BackingField;

	[DebuggerBrowsable(DebuggerBrowsableState.Never)]
	private FontTextureRebuildCallback m_FontTextureRebuildCallback__BackingField;

	public extern Material material
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		set;
	}

	public extern string[] fontNames
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		set;
	}

	public extern CharacterInfo[] characterInfo
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		set;
	}

	[EditorBrowsable(EditorBrowsableState.Never)]
	[Obsolete("Font.textureRebuildCallback has been deprecated. Use Font.textureRebuilt instead.")]
	public FontTextureRebuildCallback textureRebuildCallback
	{
		get
		{
			return m_FontTextureRebuildCallback__BackingField;
		}
		set
		{
			m_FontTextureRebuildCallback__BackingField = value;
		}
	}

	public extern bool dynamic
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	public extern int ascent
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	public extern int lineHeight
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	public extern int fontSize
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	public static event Action<Font> textureRebuilt
	{
		add
		{
			Action<Font> action = textureRebuilt__BackingField;
			Action<Font> action2;
			do
			{
				action2 = action;
				action = Interlocked.CompareExchange(ref textureRebuilt__BackingField, (Action<Font>)Delegate.Combine(action2, value), action);
			}
			while ((object)action != action2);
		}
		remove
		{
			Action<Font> action = textureRebuilt__BackingField;
			Action<Font> action2;
			do
			{
				action2 = action;
				action = Interlocked.CompareExchange(ref textureRebuilt__BackingField, (Action<Font>)Delegate.Remove(action2, value), action);
			}
			while ((object)action != action2);
		}
	}

	private event FontTextureRebuildCallback m_FontTextureRebuildCallback
	{
		add
		{
			FontTextureRebuildCallback fontTextureRebuildCallback = m_FontTextureRebuildCallback__BackingField;
			FontTextureRebuildCallback fontTextureRebuildCallback2;
			do
			{
				fontTextureRebuildCallback2 = fontTextureRebuildCallback;
				fontTextureRebuildCallback = Interlocked.CompareExchange(ref m_FontTextureRebuildCallback__BackingField, (FontTextureRebuildCallback)Delegate.Combine(fontTextureRebuildCallback2, value), fontTextureRebuildCallback);
			}
			while ((object)fontTextureRebuildCallback != fontTextureRebuildCallback2);
		}
		remove
		{
			FontTextureRebuildCallback fontTextureRebuildCallback = m_FontTextureRebuildCallback__BackingField;
			FontTextureRebuildCallback fontTextureRebuildCallback2;
			do
			{
				fontTextureRebuildCallback2 = fontTextureRebuildCallback;
				fontTextureRebuildCallback = Interlocked.CompareExchange(ref m_FontTextureRebuildCallback__BackingField, (FontTextureRebuildCallback)Delegate.Remove(fontTextureRebuildCallback2, value), fontTextureRebuildCallback);
			}
			while ((object)fontTextureRebuildCallback != fontTextureRebuildCallback2);
		}
	}

	public Font()
	{
		Internal_CreateFont(this, null);
	}

	public Font(string name)
	{
		Internal_CreateFont(this, name);
	}

	private Font(string[] names, int size)
	{
		Internal_CreateDynamicFont(this, names, size);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	public static extern string[] GetOSInstalledFontNames();

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void Internal_CreateFont([Writable] Font _font, string name);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void Internal_CreateDynamicFont([Writable] Font _font, string[] _names, int size);

	public static Font CreateDynamicFontFromOSFont(string fontname, int size)
	{
		return new Font(new string[1] { fontname }, size);
	}

	public static Font CreateDynamicFontFromOSFont(string[] fontnames, int size)
	{
		return new Font(fontnames, size);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	public extern bool HasCharacter(char c);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	public extern void RequestCharactersInTexture(string characters, [UnityEngine.Internal.DefaultValue("0")] int size, [UnityEngine.Internal.DefaultValue("FontStyle.Normal")] FontStyle style);

	[ExcludeFromDocs]
	public void RequestCharactersInTexture(string characters, int size)
	{
		FontStyle style = FontStyle.Normal;
		RequestCharactersInTexture(characters, size, style);
	}

	[ExcludeFromDocs]
	public void RequestCharactersInTexture(string characters)
	{
		FontStyle style = FontStyle.Normal;
		int size = 0;
		RequestCharactersInTexture(characters, size, style);
	}

	[RequiredByNativeCode]
	private static void InvokeTextureRebuilt_Internal(Font font)
	{
		textureRebuilt__BackingField?.Invoke(font);
		if (font.m_FontTextureRebuildCallback__BackingField != null)
		{
			font.m_FontTextureRebuildCallback__BackingField();
		}
	}

	public static int GetMaxVertsForString(string str)
	{
		return str.Length * 4 + 4;
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	public extern bool GetCharacterInfo(char ch, out CharacterInfo info, [UnityEngine.Internal.DefaultValue("0")] int size, [UnityEngine.Internal.DefaultValue("FontStyle.Normal")] FontStyle style);

	[ExcludeFromDocs]
	public bool GetCharacterInfo(char ch, out CharacterInfo info, int size)
	{
		FontStyle style = FontStyle.Normal;
		return GetCharacterInfo(ch, out info, size, style);
	}

	[ExcludeFromDocs]
	public bool GetCharacterInfo(char ch, out CharacterInfo info)
	{
		FontStyle style = FontStyle.Normal;
		int size = 0;
		return GetCharacterInfo(ch, out info, size, style);
	}
}
