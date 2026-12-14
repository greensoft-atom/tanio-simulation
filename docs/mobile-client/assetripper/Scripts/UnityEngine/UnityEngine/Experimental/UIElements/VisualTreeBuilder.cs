#define UNITY_ASSERTIONS
using System;
using System.Collections.Generic;

namespace UnityEngine.Experimental.UIElements;

internal class VisualTreeBuilder
{
	private struct ViewState(int childIndex)
	{
		public readonly int childIndex = childIndex;
	}

	private Recycler m_ElementPool;

	private VisualContainer m_CurrentContainer;

	private ViewState m_CurrentViewState;

	private Stack<ViewState> m_ViewStates;

	public VisualContainer topLevelVisualContainer { get; private set; }

	public bool verbose { get; set; }

	public IMScrollView currentScrollView { get; private set; }

	public VisualTreeBuilder(Recycler r)
	{
		m_ElementPool = r;
		m_ViewStates = new Stack<ViewState>();
		m_CurrentContainer = null;
		m_CurrentViewState = new ViewState(0);
		topLevelVisualContainer = null;
		verbose = false;
		currentScrollView = null;
	}

	public void NextView<TType>(out TType view) where TType : IMContainer, new()
	{
		NextElement<TType>(out view);
		m_CurrentContainer = view;
		m_ViewStates.Push(m_CurrentViewState);
		m_CurrentViewState = new ViewState(0);
		if (m_CurrentContainer is IMScrollView iMScrollView)
		{
			currentScrollView = iMScrollView;
		}
	}

	public void EndView()
	{
		if (m_ViewStates.Count < 1)
		{
			Debug.Assert(m_CurrentContainer == topLevelVisualContainer);
			if (verbose)
			{
				Debug.LogError("Unexpected call to EndView()");
			}
			return;
		}
		if (m_CurrentContainer.childrenCount > m_CurrentViewState.childIndex)
		{
			RecycleDescendants(m_CurrentContainer, m_CurrentViewState.childIndex);
		}
		Debug.Assert(m_CurrentContainer.parent != null);
		if (m_CurrentContainer is IMScrollView)
		{
			VisualContainer parent = m_CurrentContainer.parent;
			IMScrollView iMScrollView = parent as IMScrollView;
			while (parent != null && iMScrollView == null)
			{
				parent = parent.parent;
				iMScrollView = parent as IMScrollView;
			}
			currentScrollView = iMScrollView;
		}
		m_CurrentViewState = m_ViewStates.Pop();
		m_CurrentContainer = m_CurrentContainer.parent;
	}

	public void BeginGUI(VisualContainer container)
	{
		topLevelVisualContainer = container;
		m_CurrentContainer = topLevelVisualContainer;
		m_CurrentViewState = new ViewState(0);
		m_ViewStates.Clear();
	}

	public void EndGUI()
	{
		if (topLevelVisualContainer == null)
		{
			Debug.Log("topLevelVisualContainer == null");
			return;
		}
		if (m_CurrentContainer != topLevelVisualContainer)
		{
			if (verbose)
			{
				Debug.LogWarning("Non-symmetrical VisualContainer calls to GUI");
			}
			while (m_CurrentContainer != topLevelVisualContainer)
			{
				EndView();
			}
		}
		if (topLevelVisualContainer.childrenCount > m_CurrentViewState.childIndex)
		{
			RecycleDescendants(topLevelVisualContainer, m_CurrentViewState.childIndex);
		}
		topLevelVisualContainer = null;
		m_CurrentContainer = null;
	}

	public void NextElement<TType>(out TType widget) where TType : VisualElement, IOnGUIHandler, new()
	{
		Type typeFromHandle = typeof(TType);
		widget = (TType)null;
		if (m_CurrentViewState.childIndex >= m_CurrentContainer.childrenCount)
		{
			widget = m_ElementPool.TryReuse<TType>() ?? new TType();
			m_CurrentContainer.AddChild(widget);
		}
		else
		{
			VisualElement childAt = m_CurrentContainer.GetChildAt(m_CurrentViewState.childIndex);
			if (childAt.GetType() == typeFromHandle)
			{
				widget = childAt as TType;
			}
			else
			{
				if (childAt is IOnGUIHandler { id: 0 } onGUIHandler && !(onGUIHandler is VisualContainer))
				{
					m_CurrentContainer.RemoveChildAt(m_CurrentViewState.childIndex);
					m_ElementPool.Trash(onGUIHandler);
					NextElement<TType>(out widget);
					return;
				}
				widget = m_ElementPool.TryReuse<TType>() ?? new TType();
				m_CurrentContainer.InsertChild(m_CurrentViewState.childIndex, widget);
			}
		}
		Debug.Assert(widget != null);
		m_CurrentViewState = new ViewState(m_CurrentViewState.childIndex + 1);
	}

	private void RecycleDescendants(VisualContainer parent, int startAtIndex)
	{
		while (parent.childrenCount > startAtIndex)
		{
			VisualElement childAt = parent.GetChildAt(startAtIndex);
			if (childAt is VisualContainer parent2)
			{
				RecycleDescendants(parent2, 0);
			}
			if (childAt is IOnGUIHandler recyclable)
			{
				m_ElementPool.Trash(recyclable);
				parent.RemoveChild(childAt);
			}
			else
			{
				startAtIndex++;
			}
		}
	}
}
