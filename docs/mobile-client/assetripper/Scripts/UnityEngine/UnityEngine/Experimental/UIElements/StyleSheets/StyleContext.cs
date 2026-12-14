#define UNITY_ASSERTIONS
using System;
using System.Collections.Generic;
using UnityEngine.StyleSheets;

namespace UnityEngine.Experimental.UIElements.StyleSheets;

internal class StyleContext
{
	private struct RuleRef
	{
		public StyleComplexSelector selector;

		public StyleSheet sheet;
	}

	private List<RuleMatcher> m_Matchers;

	private List<RuleRef> m_MatchedRules;

	private VisualContainer m_VisualTree;

	private static Dictionary<long, VisualElementStyles> s_StyleCache = new Dictionary<long, VisualElementStyles>();

	public float currentPixelsPerPoint { get; set; }

	public StyleContext(VisualContainer tree)
	{
		m_VisualTree = tree;
		m_Matchers = new List<RuleMatcher>(0);
		m_MatchedRules = new List<RuleRef>(0);
	}

	private void AddMatchersFromSheet(IEnumerable<StyleSheet> styleSheets)
	{
		foreach (StyleSheet styleSheet in styleSheets)
		{
			PushStyleSheet(styleSheet);
		}
	}

	internal void GetMatchersFor(VisualElement element, List<RuleMatcher> ruleMatchers, List<StyleSheet> stylesheets)
	{
		List<VisualElement> list = new List<VisualElement>();
		list.Add(element);
		VisualContainer visualContainer = element as VisualContainer;
		if (visualContainer == null)
		{
			visualContainer = element.parent;
		}
		while (visualContainer != null)
		{
			if (visualContainer.styleSheets != null)
			{
				stylesheets.AddRange(visualContainer.styleSheets);
				AddMatchersFromSheet(visualContainer.styleSheets);
			}
			list.Add(visualContainer);
			visualContainer = visualContainer.parent;
		}
		int num = 0;
		for (int num2 = list.Count - 1; num2 >= 0; num2--)
		{
			GetMatchersFor(list, num2, num++, ruleMatchers);
		}
		m_Matchers.Clear();
	}

	private void GetMatchersFor(List<VisualElement> elements, int idx, int depth, List<RuleMatcher> ruleMatchers)
	{
		VisualElement element = elements[idx];
		int count = m_Matchers.Count;
		for (int i = 0; i < count; i++)
		{
			RuleMatcher matcher = m_Matchers[i];
			if (matcher.depth >= depth && Match(element, ref matcher))
			{
				StyleSelector[] selectors = matcher.complexSelector.selectors;
				int num = matcher.simpleSelectorIndex + 1;
				int num2 = selectors.Length;
				if (num < num2)
				{
					RuleMatcher item = new RuleMatcher
					{
						complexSelector = matcher.complexSelector,
						depth = ((selectors[num].previousRelationship != StyleSelectorRelationship.Child) ? int.MaxValue : (depth + 1)),
						simpleSelectorIndex = num,
						sheet = matcher.sheet
					};
					m_Matchers.Add(item);
				}
				else if (idx == 0)
				{
					ruleMatchers.Add(matcher);
				}
			}
		}
	}

	private void PushStyleSheet(StyleSheet styleSheetData)
	{
		StyleComplexSelector[] complexSelectors = styleSheetData.complexSelectors;
		int val = m_Matchers.Count + complexSelectors.Length;
		m_Matchers.Capacity = Math.Max(m_Matchers.Capacity, val);
		foreach (StyleComplexSelector complexSelector in complexSelectors)
		{
			m_Matchers.Add(new RuleMatcher
			{
				sheet = styleSheetData,
				complexSelector = complexSelector,
				simpleSelectorIndex = 0,
				depth = int.MaxValue
			});
		}
	}

	public void DirtyStyleSheets()
	{
		PropagateDirtyStyleSheets(m_VisualTree);
	}

	private static void PropagateDirtyStyleSheets(VisualElement e)
	{
		if (!(e is VisualContainer visualContainer))
		{
			return;
		}
		if (visualContainer.styleSheets != null)
		{
			visualContainer.LoadStyleSheetsFromPaths();
		}
		foreach (VisualElement item in visualContainer)
		{
			PropagateDirtyStyleSheets(item);
		}
	}

	public void ApplyStyles(VisualContainer subTree)
	{
		Debug.Assert(subTree.panel != null);
		UpdateStyles(subTree, 0);
		m_Matchers.Clear();
	}

	public void ApplyStyles()
	{
		ApplyStyles(m_VisualTree);
	}

	private void UpdateStyles(VisualElement element, int depth)
	{
		if (!element.IsDirty(ChangeType.Styles) && !element.IsDirty(ChangeType.StylesPath))
		{
			return;
		}
		VisualContainer visualContainer = element as VisualContainer;
		int count = m_Matchers.Count;
		if (visualContainer != null && visualContainer.styleSheets != null)
		{
			AddMatchersFromSheet(visualContainer.styleSheets);
		}
		string fullTypeName = element.fullTypeName;
		long num = fullTypeName.GetHashCode();
		num = (num * 397) ^ currentPixelsPerPoint.GetHashCode();
		m_MatchedRules.Clear();
		int count2 = m_Matchers.Count;
		for (int i = 0; i < count2; i++)
		{
			RuleMatcher matcher = m_Matchers[i];
			if (matcher.depth >= depth && Match(element, ref matcher))
			{
				StyleSelector[] selectors = matcher.complexSelector.selectors;
				int num2 = matcher.simpleSelectorIndex + 1;
				int num3 = selectors.Length;
				if (num2 < num3)
				{
					RuleMatcher item = new RuleMatcher
					{
						complexSelector = matcher.complexSelector,
						depth = ((selectors[num2].previousRelationship != StyleSelectorRelationship.Child) ? int.MaxValue : (depth + 1)),
						simpleSelectorIndex = num2,
						sheet = matcher.sheet
					};
					m_Matchers.Add(item);
				}
				else
				{
					StyleRule rule = matcher.complexSelector.rule;
					int specificity = matcher.complexSelector.specificity;
					num = (num * 397) ^ rule.GetHashCode();
					num = (num * 397) ^ specificity;
					m_MatchedRules.Add(new RuleRef
					{
						selector = matcher.complexSelector,
						sheet = matcher.sheet
					});
				}
			}
		}
		if (s_StyleCache.TryGetValue(num, out var value))
		{
			element.SetSharedStyles(value);
		}
		else
		{
			value = new VisualElementStyles(isShared: true);
			int j = 0;
			for (int count3 = m_MatchedRules.Count; j < count3; j++)
			{
				RuleRef ruleRef = m_MatchedRules[j];
				StylePropertyID[] propertyIDs = StyleSheetCache.GetPropertyIDs(ruleRef.sheet, ruleRef.selector.ruleIndex);
				value.ApplyRule(ruleRef.sheet, ruleRef.selector.specificity, ruleRef.selector.rule, propertyIDs, m_VisualTree.elementPanel.loadResourceFunc);
			}
			s_StyleCache[num] = value;
			element.SetSharedStyles(value);
		}
		if (visualContainer != null)
		{
			for (int k = 0; k < visualContainer.childrenCount; k++)
			{
				VisualElement childAt = visualContainer.GetChildAt(k);
				UpdateStyles(childAt, depth + 1);
			}
		}
		if (m_Matchers.Count > count)
		{
			m_Matchers.RemoveRange(count, m_Matchers.Count - count);
		}
	}

	private static bool Match(VisualElement element, ref RuleMatcher matcher)
	{
		bool flag = true;
		StyleSelector styleSelector = matcher.complexSelector.selectors[matcher.simpleSelectorIndex];
		int num = styleSelector.parts.Length;
		for (int i = 0; i < num; i++)
		{
			if (!flag)
			{
				break;
			}
			switch (styleSelector.parts[i].type)
			{
			case StyleSelectorType.Class:
				flag = element.ClassListContains(styleSelector.parts[i].value);
				break;
			case StyleSelectorType.ID:
				flag = element.name == styleSelector.parts[i].value;
				break;
			case StyleSelectorType.Type:
				flag = element.typeName == styleSelector.parts[i].value;
				break;
			case StyleSelectorType.PseudoClass:
			{
				int pseudoStates = (int)element.pseudoStates;
				flag = (styleSelector.pseudoStateMask & pseudoStates) == styleSelector.pseudoStateMask;
				flag &= (styleSelector.negatedPseudoStateMask & ~pseudoStates) == styleSelector.negatedPseudoStateMask;
				break;
			}
			default:
				flag = false;
				break;
			case StyleSelectorType.Wildcard:
				break;
			}
		}
		return flag;
	}
}
