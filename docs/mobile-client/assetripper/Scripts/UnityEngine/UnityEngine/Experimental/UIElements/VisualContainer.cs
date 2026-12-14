using System;
using System.Collections;
using System.Collections.Generic;
using UnityEngine.CSSLayout;
using UnityEngine.Experimental.UIElements.StyleEnums;
using UnityEngine.Experimental.UIElements.StyleSheets;
using UnityEngine.StyleSheets;

namespace UnityEngine.Experimental.UIElements;

public class VisualContainer : VisualElement, IEnumerable<VisualElement>, IEnumerable
{
	public struct Enumerator(ref List<VisualElement> list) : IEnumerator<VisualElement>, IDisposable, IEnumerator
	{
		private List<VisualElement>.Enumerator m_Enumerator = list.GetEnumerator();

		object IEnumerator.Current => Current;

		public VisualElement Current => m_Enumerator.Current;

		public void Dispose()
		{
			m_Enumerator.Dispose();
		}

		public void Reset()
		{
			((IEnumerator)m_Enumerator).Reset();
		}

		public bool MoveNext()
		{
			return m_Enumerator.MoveNext();
		}
	}

	private List<VisualElement> m_Children = new List<VisualElement>();

	private List<StyleSheet> m_StyleSheets;

	private List<string> m_StyleSheetPaths;

	internal IEnumerable<StyleSheet> styleSheets
	{
		get
		{
			if (m_StyleSheets == null)
			{
				LoadStyleSheetsFromPaths();
				if (m_StyleSheets == null)
				{
					m_StyleSheets = new List<StyleSheet>();
				}
			}
			return m_StyleSheets;
		}
	}

	public bool clipChildren { get; set; }

	public int childrenCount => m_Children.Count;

	public FlexDirection flexDirection
	{
		get
		{
			return (FlexDirection)m_Styles.flexDirection.value;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.flexDirection = Style<int>.Create((int)value);
			base.cssNode.FlexDirection = (CSSFlexDirection)value;
		}
	}

	public Align alignItems
	{
		get
		{
			return (Align)m_Styles.alignItems.value;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.alignItems = Style<int>.Create((int)value);
			base.cssNode.AlignItems = (CSSAlign)value;
		}
	}

	public Align alignContent
	{
		get
		{
			return (Align)m_Styles.alignContent.value;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.alignContent = Style<int>.Create((int)value);
			base.cssNode.AlignContent = (CSSAlign)value;
		}
	}

	public Justify justifyContent
	{
		get
		{
			return (Justify)m_Styles.justifyContent.value;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.justifyContent = Style<int>.Create((int)value);
			base.cssNode.JustifyContent = (CSSJustify)value;
		}
	}

	public Wrap flexWrap
	{
		get
		{
			return (Wrap)m_Styles.flexWrap.value;
		}
		set
		{
			EnsureInlineStyles();
			m_Styles.flexWrap = Style<int>.Create((int)value);
			base.cssNode.Wrap = (CSSWrap)value;
		}
	}

	public VisualContainer()
	{
		clipChildren = true;
		base.cssNode.SetMeasureFunction(null);
	}

	public Enumerator GetEnumerator()
	{
		return new Enumerator(ref m_Children);
	}

	IEnumerator<VisualElement> IEnumerable<VisualElement>.GetEnumerator()
	{
		return GetEnumerator();
	}

	IEnumerator IEnumerable.GetEnumerator()
	{
		return GetEnumerator();
	}

	internal override void ChangePanel(BaseVisualElementPanel p)
	{
		if (p != base.panel)
		{
			base.ChangePanel(p);
			m_StyleSheets = null;
			Dirty(ChangeType.Styles);
			for (int i = 0; i < m_Children.Count; i++)
			{
				m_Children[i].ChangePanel(p);
			}
		}
	}

	public void AddChild(VisualElement child)
	{
		if (child == null)
		{
			throw new ArgumentException("Cannot add null child");
		}
		if (child.parent != null)
		{
			child.parent.RemoveChild(child);
		}
		child.parent = this;
		m_Children.Add(child);
		base.cssNode.Insert(base.cssNode.Count, child.cssNode);
		child.Dirty(ChangeType.Styles);
		child.PropagateChangesToParents();
	}

	public void InsertChild(int index, VisualElement child)
	{
		if (child == null)
		{
			throw new ArgumentException("Cannot insert null child");
		}
		if (index > m_Children.Count)
		{
			throw new IndexOutOfRangeException("Index out of range: " + index);
		}
		if (child.parent != null)
		{
			child.parent.RemoveChild(child);
		}
		child.parent = this;
		m_Children.Insert(index, child);
		base.cssNode.Insert(index, child.cssNode);
		child.Dirty(ChangeType.Styles);
		child.PropagateChangesToParents();
	}

	public void RemoveChild(VisualElement child)
	{
		if (child == null)
		{
			throw new ArgumentException("Cannot add null child");
		}
		if (child.parent != this)
		{
			throw new ArgumentException("This visualElement is not my child");
		}
		child.parent = null;
		m_Children.Remove(child);
		base.cssNode.RemoveAt(base.cssNode.IndexOf(child.cssNode));
	}

	public void RemoveChildAt(int index)
	{
		if (index < 0 || index >= m_Children.Count)
		{
			throw new IndexOutOfRangeException("Index out of range: " + index);
		}
		VisualElement visualElement = m_Children[index];
		visualElement.parent = null;
		m_Children.RemoveAt(index);
		base.cssNode.RemoveAt(index);
	}

	public void ClearChildren()
	{
		for (int i = 0; i < m_Children.Count; i++)
		{
			m_Children[i].parent = null;
		}
		m_Children.Clear();
		base.cssNode.Clear();
	}

	public VisualElement GetChildAt(int index)
	{
		return m_Children[index];
	}

	public bool ContainsChild(VisualElement elem)
	{
		for (int i = 0; i < m_Children.Count; i++)
		{
			if (m_Children[i] == elem)
			{
				return true;
			}
		}
		return false;
	}

	public void AddStyleSheetPath(string sheetPath)
	{
		if (m_StyleSheetPaths == null)
		{
			m_StyleSheetPaths = new List<string>();
		}
		m_StyleSheetPaths.Add(sheetPath);
		m_StyleSheets = null;
		Dirty(ChangeType.Styles);
	}

	public void RemoveStyleSheetPath(string sheetPath)
	{
		if (m_StyleSheetPaths == null)
		{
			Debug.LogWarning("Attempting to remove from null style sheet path list");
			return;
		}
		m_StyleSheetPaths.Remove(sheetPath);
		m_StyleSheets = null;
		Dirty(ChangeType.Styles);
	}

	public bool HasStyleSheetPath(string sheetPath)
	{
		return m_StyleSheetPaths != null && m_StyleSheetPaths.Contains(sheetPath);
	}

	internal void LoadStyleSheetsFromPaths()
	{
		if (m_StyleSheetPaths == null || base.elementPanel == null)
		{
			return;
		}
		m_StyleSheets = new List<StyleSheet>();
		foreach (string styleSheetPath in m_StyleSheetPaths)
		{
			StyleSheet styleSheet = base.elementPanel.loadResourceFunc(styleSheetPath, typeof(StyleSheet)) as StyleSheet;
			if (styleSheet != null)
			{
				int i = 0;
				for (int num = styleSheet.complexSelectors.Length; i < num; i++)
				{
					styleSheet.complexSelectors[i].CachePseudoStateMasks();
				}
				m_StyleSheets.Add(styleSheet);
			}
			else
			{
				Debug.LogWarning($"Style sheet not found for path \"{styleSheetPath}\"");
			}
		}
	}
}
